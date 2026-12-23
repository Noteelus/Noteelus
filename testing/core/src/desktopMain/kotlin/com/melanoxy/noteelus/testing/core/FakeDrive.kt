package com.melanoxy.noteelus.testing.core

import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ROOT
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DrivePermission
import com.melanoxy.noteelus.core.drive.SecondaryDriveAccount
import com.melanoxy.noteelus.core.drive.kind
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant

// Google Drive v3 as sync uses it, in memory, behind a Ktor MockEngine: the folders and files,
// trashing that reaches into a trashed folder as Drive's does, the multipart uploads, the pages of
// a listing, the tokens it takes. Each device makes its own engine on the same Drive
// idPrefix: the ids of another Google account never meet this one's, as on Drive. Long enough for
// the app to take them for ids of Drive (10 characters or more)
class FakeDrive(private val idPrefix: String = "fakeDriveFile") {

    class File(
        val id: String,
        var name: String,
        val isFolder: Boolean,
        val parents: MutableList<String>,
        var explicitlyTrashed: Boolean = false,
        var content: String = "",
        var bytes: ByteArray? = null, // a file sent as bytes, an attachment
        var thumbnailBytes: ByteArray? = null,
        var revision: Int = 1,
        var version: Int = 1, // any change, as Drive's `version`
        var modifiedTime: Instant,
        val createdTime: Instant,
        val appProperties: MutableMap<String, String>,
        var reportedSize: Long? = null, // a size Drive says that is not the bytes', as a broken answer
        // Any metadata Drive was sent beyond what the fake keeps (a description, `properties`…), so
        // that a scan of what Drive holds sees it too
        var otherMetadata: String = "",
        val permissions: MutableList<DrivePermission> = mutableListOf(),
        var mimeType: String = "",
    )

    private val keptMetadata = setOf("name", "parents", "mimeType", "appProperties", "trashed")

    private fun File.remember(metadata: JsonObject) {
        metadata.filterKeys { it !in keptMetadata }.takeIf { it.isNotEmpty() }?.let { otherMetadata += it.toString() }
    }

    val files = linkedMapOf<String, File>()
    val validTokens = mutableSetOf("token-1")
    var accountEmail = "owner@example.com" // what Drive's about says of the account
    var quotaUsageBytes: Long = 4_200_000_000L
    var quotaLimitBytes: Long? = 15_000_000_000L
    var maxPageSize = 1000
    val requests = mutableListOf<String>() // method and path of each request answered

    // The network goes down, from now on (offline), or after so many more requests. With
    // loseAnswers, the request at the cut is done on Drive and its answer is what gets lost
    var offline = false
    var requestsBeforeCut: Int? = null
    var loseAnswers = false

    // Answers given before Drive looks at a request: a status and its body
    val scripted = ArrayDeque<Pair<Int, String>>()

    // Runs before each answer, with the method and the path: what a device does while a sync waits on Drive
    var beforeAnswer: (suspend (method: String, path: String) -> Unit)? = null

    private var nextId = 1
    private var nextChangeSeq = 1

    private data class FileSnapshot(
        val id: String,
        val name: String,
        val parents: List<String>,
        val trashed: Boolean,
        val revision: Int,
        val version: Int,
        val md5: String,
        val modifiedTime: Instant,
        val appProperties: Map<String, String>,
        val size: Long?,
        val hasThumb: Boolean,
    )

    private val changeSnapshots = mutableMapOf<String, Map<String, FileSnapshot>>()
    private val goneForGood = mutableListOf<String>() // in order, for the changes that say a file is gone
    private val goneAtToken = mutableMapOf<String, Int>()
    private val changePageCursors = mutableMapOf<String, Pair<List<JsonObject>, String>>()

    private fun snapshotOf(file: File): FileSnapshot = FileSnapshot(
        id = file.id,
        name = file.name,
        parents = file.parents.toList(),
        trashed = isTrashed(file),
        revision = file.revision,
        version = file.version,
        md5 = md5Hex(file.bytes ?: file.content.encodeToByteArray()),
        modifiedTime = file.modifiedTime,
        appProperties = file.appProperties.toMap(),
        size = if (file.isFolder) null else (file.reportedSize ?: file.bytes?.size?.toLong() ?: file.content.encodeToByteArray().size.toLong()),
        hasThumb = file.thumbnailBytes != null,
    )

    private fun newChangeToken(): String {
        val token = "$idPrefix-chg-${nextChangeSeq++}"
        changeSnapshots[token] = files.values.associate { it.id to snapshotOf(it) }
        goneAtToken[token] = goneForGood.size
        return token
    }

    fun expireChangeTokens() {
        changeSnapshots.clear()
        changePageCursors.clear()
    }

    // Each change at a later millisecond, so times tell changes apart
    private var lastTime = Instant.fromEpochMilliseconds(0)
    private fun now(): Instant {
        val now = Clock.System.now()
        lastTime = if (now > lastTime) now else Instant.fromEpochMilliseconds(lastTime.toEpochMilliseconds() + 1)
        return lastTime
    }

    fun engine() = MockEngine { request -> handle(request) }

    internal suspend fun handleForRouter(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData =
        with(scope) { handle(request) }

    fun isTrashed(file: File): Boolean = file.explicitlyTrashed || file.parents.any { parent -> files[parent]?.let(::isTrashed) == true }

    fun root(): File? = files.values.firstOrNull { it.appProperties[DRIVE_KIND] == DRIVE_KIND_ROOT && !isTrashed(it) }

    fun childrenOf(folder: File): List<File> = files.values.filter { folder.id in it.parents }

    fun folderNamed(name: String): File = files.values.single { it.isFolder && it.name == name && it.appProperties[DRIVE_KIND] == DRIVE_KIND_FOLDER }

    fun noteFiles(): List<File> = files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }

    fun attachmentFiles(): List<File> = files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_ATTACHMENT }

    // A file download fails while this says so, as a connection cut in the middle of a large file
    var failDownloads = false

    // The resumable uploads started and not finished: their metadata and the bytes Drive holds of
    // them, by the session's id
    private val uploadSessions = mutableMapOf<String, JsonObject>()
    private val uploadedSoFar = mutableMapOf<String, java.io.ByteArrayOutputStream>()
    private var location: String? = null
    private var range: String? = null // the Range of a 308, Resume Incomplete
    private var responseContentRange: String? = null

    val rangeRequests = mutableListOf<LongRange>()

    // The size of the body of each piece of an upload, in order
    val pieceSizes = mutableListOf<Int>()

    // What the owner does by hand on Drive's site
    fun renameByHand(file: File, name: String) {
        file.name = name
        file.version++
        file.modifiedTime = now()
    }

    // What an external client (such as a Google Drive MCP AI agent) does when editing an existing
    // Noteelus-owned file on Drive: content, revision, version and modifiedTime advance, while
    // Noteelus's private appProperties stay untouched.
    fun editExternally(file: File, newContent: String) {
        file.content = newContent
        file.revision++
        file.version++
        file.modifiedTime = now()
    }

    fun agentFile(kind: String): File? = files.values
        .filter { it.appProperties[DRIVE_KIND] == kind && !isTrashed(it) }
        .minWithOrNull(compareBy<File> { it.createdTime }.thenBy { it.id })

    fun deleteForGoodByHand(file: File) {
        childrenOf(file).forEach { deleteForGoodByHand(it) }
        files.remove(file.id)
        goneForGood += file.id
    }

    private suspend fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        if (offline) throw IOException("offline")
        beforeAnswer?.invoke(request.method.value, request.url.encodedPath)
        // The files go three at a time: Drive answers one request at a time here
        val (answer, extra, bytes) = synchronized(this@FakeDrive) { reply(request) }
        val contentType = mediaContentType ?: "application/json"
        val headers = headersOf(HttpHeaders.ContentType to listOf(contentType), *extra.map { (name, value) -> name to listOf(value) }.toTypedArray())
        val status = HttpStatusCode.fromValue(answer.first)
        return if (bytes != null) respond(bytes, status, headers) else respond(answer.second, status, headers)
    }

    // Inside the lock: the answer, the Location or the Range of a resumable upload and the bytes of a file
    private fun reply(request: HttpRequestData): Triple<Pair<Int, String>, Map<String, String>, ByteArray?> {
        val cut = requestsBeforeCut
        val cutHere = cut != null && cut <= 0
        if (cut != null) requestsBeforeCut = cut - 1
        if (cutHere && !loseAnswers) {
            offline = true
            throw IOException("cut")
        }

        val token = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")
        location = null
        range = null
        responseContentRange = null
        mediaBytes = null
        mediaContentType = null
        val answer = when {
            scripted.isNotEmpty() -> scripted.removeFirst()
            request.method == HttpMethod.Get &&
                ((request.url.host == "drive.google.com" && request.url.encodedPath == "/uc") ||
                    (request.url.host == "drive.usercontent.google.com" && request.url.encodedPath == "/download")) ->
                answerPublicDownload(request)
            // A thumbnail's link opens by itself: the account's token never goes to its host
            isThumbnail(request) && token != null -> 403 to "{}"
            token !in validTokens && !isThumbnail(request) -> 401 to """{"error":{"code":401,"errors":[{"reason":"authError"}]}}"""
            isThumbnail(request) -> {
                val idAndSize = request.url.encodedPath.removePrefix("/drive/thumb/")
                val targetId = idAndSize.substringBefore('=')
                val thumb = files[targetId]?.thumbnailBytes
                if (thumb != null) {
                    mediaBytes = thumb
                    mediaContentType = "image/jpeg"
                    200 to ""
                } else {
                    404 to "{}"
                }
            }
            else -> answer(request)
        }
        requests += "${request.method.value} ${request.url.encodedPath}"
        if (cutHere) {
            offline = true
            throw IOException("cut after the change")
        }
        val extra = buildMap {
            location?.let { put(HttpHeaders.Location, it) }
            range?.let { put("Range", it) }
            responseContentRange?.let { put(HttpHeaders.ContentRange, it) }
        }
        return Triple(answer, extra, mediaBytes)
    }

    private fun isThumbnail(request: HttpRequestData) = request.method == HttpMethod.Get &&
        request.url.host == "lh3.googleusercontent.com" &&
        request.url.encodedPath.startsWith("/drive/thumb/")

    // The bytes of the answer, for a file sent as bytes
    private var mediaBytes: ByteArray? = null
    private var mediaContentType: String? = null

    private fun effectivePermissions(file: File): List<DrivePermission> {
        val perms = mutableListOf<DrivePermission>()
        perms += file.permissions
        file.parents.forEach { parentId ->
            files[parentId]?.let { parent -> perms += effectivePermissions(parent) }
        }
        return perms
    }

    fun addRawFile(name: String, bytes: ByteArray, content: String = ""): File {
        val id = "$idPrefix-${nextId++}"
        val ts = now()
        return File(
            id = id,
            name = name,
            isFolder = false,
            parents = mutableListOf(),
            content = content,
            bytes = bytes,
            modifiedTime = ts,
            createdTime = ts,
            appProperties = mutableMapOf(),
        ).also { files[id] = it }
    }

    fun grantAnyoneReader(fileId: String) {
        val file = files[fileId] ?: return
        if (file.permissions.none { it.type == "anyone" }) {
            file.permissions += DrivePermission(id = "anyone", type = "anyone", role = "reader")
        }
    }

    fun isPubliclyReadable(fileId: String): Boolean =
        files[fileId]?.let { isPubliclyReadable(it) } == true

    private fun isPubliclyReadable(file: File): Boolean =
        !isTrashed(file) && effectivePermissions(file).any { it.type == "anyone" }

    var simulateVirusScanPageForBytes = false

    private fun answerPublicDownload(request: HttpRequestData): Pair<Int, String> {
        val id = request.url.parameters["id"]
        val file = id?.let { files[it] }
        if (file == null || !isPubliclyReadable(file)) {
            location = "https://accounts.google.com/ServiceLogin"
            return 302 to ""
        }
        if (simulateVirusScanPageForBytes && file.bytes != null && request.url.host == "drive.google.com") {
            mediaContentType = "text/html"
            return 200 to """<html><form action="https://drive.usercontent.google.com/download"><input name="uuid" value="scan-uuid-1"></form></html>"""
        }
        val bytes = file.bytes
        if (bytes != null) {
            mediaBytes = bytes
            mediaContentType = "application/octet-stream"
            return 200 to ""
        }
        mediaContentType = "text/plain"
        return 200 to file.content
    }

    private fun answer(request: HttpRequestData): Pair<Int, String> {
        val path = request.url.encodedPath
        val parameters = request.url.parameters
        if (path == "/drive/v3/about") {
            val limit = quotaLimitBytes?.let { ""","limit":"$it"""" }.orEmpty()
            return 200 to """{"user":{"emailAddress":"$accountEmail"},"storageQuota":{"usage":"$quotaUsageBytes"$limit}}"""
        }
        if (path == "/drive/v3/changes/startPageToken" && request.method == HttpMethod.Get) {
            val token = newChangeToken()
            return 200 to """{"startPageToken":"$token"}"""
        }
        if (path == "/drive/v3/changes" && request.method == HttpMethod.Get) {
            return answerChanges(parameters["pageToken"], parameters["pageSize"]?.toIntOrNull() ?: maxPageSize)
        }
        val permMatch = Regex("^/drive/v3/files/([^/]+)/permissions(?:/([^/]+))?$").find(path)
        if (permMatch != null) {
            val fileId = permMatch.groupValues[1]
            val permId = permMatch.groupValues[2].takeIf { it.isNotEmpty() }
            val file = files[fileId] ?: return 404 to """{"error":{"code":404,"errors":[{"reason":"notFound"}]}}"""
            return when (request.method) {
                HttpMethod.Get -> {
                    val permsJson = buildJsonObject {
                        put("permissions", buildJsonArray {
                            file.permissions.forEach { p ->
                                add(buildJsonObject {
                                    put("id", p.id)
                                    put("type", p.type)
                                    put("role", p.role)
                                })
                            }
                        })
                    }
                    200 to permsJson.toString()
                }
                HttpMethod.Post -> {
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    val type = body["type"]?.jsonPrimitive?.content ?: "anyone"
                    val role = body["role"]?.jsonPrimitive?.content ?: "reader"
                    val perm = DrivePermission(id = "perm-${nextId++}", type = type, role = role)
                    file.permissions += perm
                    200 to buildJsonObject {
                        put("id", perm.id)
                        put("type", perm.type)
                        put("role", perm.role)
                    }.toString()
                }
                HttpMethod.Delete -> {
                    val removed = permId != null && file.permissions.removeAll { it.id == permId }
                    if (!removed) 404 to """{"error":{"code":404,"errors":[{"reason":"notFound"}]}}""" else 204 to ""
                }
                else -> 400 to ""
            }
        }
        val copyMatch = Regex("^/drive/v3/files/([^/]+)/copy$").find(path)
        if (copyMatch != null && request.method == HttpMethod.Post) {
            val sourceId = copyMatch.groupValues[1]
            val source = files[sourceId] ?: return 404 to """{"error":{"code":404,"errors":[{"reason":"notFound"}]}}"""
            val metadata = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            val time = now()
            val copied = File(
                id = "$idPrefix-${nextId++}",
                name = metadata["name"]?.jsonPrimitive?.content ?: source.name,
                isFolder = source.isFolder,
                parents = metadata["parents"]?.jsonArray?.map { it.jsonPrimitive.content }?.toMutableList() ?: source.parents.toMutableList(),
                content = source.content,
                bytes = source.bytes?.copyOf(),
                modifiedTime = time,
                createdTime = time,
                appProperties = metadata["appProperties"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }?.toMutableMap()
                    ?: source.appProperties.toMutableMap(),
                mimeType = source.mimeType,
            )
            files[copied.id] = copied
            return 200 to json(copied).toString()
        }
        val upload = path.startsWith("/upload/")
        val id = path.substringAfter("/files", "").removePrefix("/").takeIf { it.isNotEmpty() }
        val file = id?.let { files[it] }
        if (id != null && file == null) return 404 to """{"error":{"code":404,"errors":[{"reason":"notFound"}]}}"""
        return when (request.method) {
            HttpMethod.Get -> if (file == null) 200 to list(parameters["q"].orEmpty(), parameters["pageToken"], parameters["pageSize"]?.toInt() ?: error("no pageSize in ${request.url}"))
            else if (parameters["alt"] == "media" && file.bytes != null) {
                if (failDownloads) {
                    503 to """{"error":{"code":503,"errors":[{"reason":"backendError"}]}}"""
                } else {
                    val allBytes = file.bytes!!
                    val rangeHeader = request.headers[HttpHeaders.Range]
                    if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val spec = rangeHeader.removePrefix("bytes=").trim()
                        val start = spec.substringBefore('-').toLongOrNull() ?: 0L
                        val endInclusive = spec.substringAfter('-', "").toLongOrNull()
                            ?.coerceAtMost(allBytes.size.toLong() - 1L)
                            ?: (allBytes.size.toLong() - 1L)
                        if (start >= allBytes.size || endInclusive < start) {
                            responseContentRange = "bytes */${allBytes.size}"
                            416 to ""
                        } else {
                            rangeRequests += start..endInclusive
                            mediaBytes = allBytes.copyOfRange(start.toInt(), endInclusive.toInt() + 1)
                            responseContentRange = "bytes $start-$endInclusive/${allBytes.size}"
                            206 to ""
                        }
                    } else {
                        200 to "".also { mediaBytes = allBytes }
                    }
                }
            }
            else if (parameters["alt"] == "media") 200 to file.content
            else 200 to json(file).toString()
            HttpMethod.Post -> if (parameters["uploadType"] == "resumable") {
                val session = "session-${nextId++}"
                uploadSessions[session] = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                location = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&upload_id=$session"
                200 to "{}"
            } else 200 to json(create(request, upload)).toString()
            HttpMethod.Put -> piece(request, parameters["upload_id"].orEmpty())
            HttpMethod.Patch -> {
                update(file!!, request, upload, parameters["addParents"], parameters["removeParents"])
                200 to json(file).toString()
            }
            HttpMethod.Delete -> {
                deleteForGoodByHand(file!!)
                204 to ""
            }
            else -> 400 to ""
        }
    }

    // A piece of a resumable upload, « bytes a-b/total », or the question of where it stands,
    // « bytes */total », as Drive answers them: 308 with the Range held until the last piece, which
    // makes the file. A piece that does not start where Drive stopped is refused
    private fun piece(request: HttpRequestData, session: String): Pair<Int, String> {
        val metadata = uploadSessions[session] ?: return 404 to "{}"
        val held = uploadedSoFar.getOrPut(session) { java.io.ByteArrayOutputStream() }
        val body = (request.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes()
        val contentRange = request.headers[HttpHeaders.ContentRange]
        val total = contentRange?.substringAfter('/')?.toLong() ?: body.size.toLong()
        if (contentRange == null || !contentRange.startsWith("bytes */")) {
            pieceSizes += body.size
            val start = contentRange?.removePrefix("bytes ")?.substringBefore('-')?.toLong() ?: 0L
            if (start != held.size().toLong()) return 400 to "{}"
            held.write(body)
        }
        if (held.size().toLong() == total) {
            uploadSessions.remove(session)
            uploadedSoFar.remove(session)
            return 200 to json(create(metadata, null).also { it.bytes = held.toByteArray() }).toString()
        }
        if (held.size() > 0) range = "bytes=0-${held.size() - 1}"
        return 308 to ""
    }

    private fun answerChanges(pageToken: String?, requestedPageSize: Int): Pair<Int, String> {
        if (pageToken.isNullOrBlank()) {
            return 400 to """{"error":{"code":400,"errors":[{"reason":"invalid"}]}}"""
        }
        val (allChanges, finalNewToken) = changePageCursors.remove(pageToken) ?: run {
            val oldSnap = changeSnapshots[pageToken]
                ?: return 400 to """{"error":{"code":400,"errors":[{"reason":"invalid"}]}}"""
            val entries = mutableListOf<JsonObject>()
            // A file made and deleted since the token is said to be gone too, as Drive does
            for (removedId in oldSnap.keys + goneForGood.drop(goneAtToken[pageToken] ?: 0) - files.keys) {
                entries += buildJsonObject {
                    put("fileId", removedId)
                    put("removed", true)
                }
            }
            for ((id, file) in files) {
                if (oldSnap[id] != snapshotOf(file)) {
                    entries += buildJsonObject {
                        put("fileId", id)
                        put("removed", false)
                        put("file", json(file))
                    }
                }
            }
            val newToken = newChangeToken()
            entries to newToken
        }
        val size = minOf(requestedPageSize, maxPageSize).coerceAtLeast(1)
        val page = allChanges.take(size)
        val rest = allChanges.drop(size)
        val body = buildJsonObject {
            put("changes", buildJsonArray { page.forEach { add(it) } })
            if (rest.isNotEmpty()) {
                val nextCursor = "$idPrefix-chg-page-${nextChangeSeq++}"
                changePageCursors[nextCursor] = rest to finalNewToken
                put("nextPageToken", nextCursor)
            } else {
                put("newStartPageToken", finalNewToken)
            }
        }.toString()
        return 200 to body
    }

    private fun list(query: String, pageToken: String?, pageSize: Int): String {
        val propPredicates = Regex("appProperties has \\{ key='([^']+)' and value='([^']+)' \\}")
            .findAll(query)
            .toList()
        val kinds = propPredicates
            .filter { it.groupValues[1] == DRIVE_KIND }
            .map { it.groupValues[2] }
            .toSet()
        val extraProps = propPredicates
            .filter { it.groupValues[1] != DRIVE_KIND }
            .map { it.groupValues[1] to it.groupValues[2] }
        val parent = Regex("'([^']+)' in parents").find(query)?.groupValues?.get(1)
        val matching = files.values
            .filter { kinds.isEmpty() || it.appProperties[DRIVE_KIND] in kinds }
            .filter { file -> extraProps.all { (k, v) -> file.appProperties[k] == v } }
            .filter { parent == null || parent in it.parents }
            .filter { "trashed = false" !in query || !isTrashed(it) }
            .sortedBy { it.createdTime }
        val start = pageToken?.toInt() ?: 0
        val size = minOf(pageSize, maxPageSize)
        val page = matching.drop(start).take(size)
        return buildJsonObject {
            put("files", buildJsonArray { page.forEach { add(json(it)) } })
            if (start + size < matching.size) put("nextPageToken", (start + size).toString())
        }.toString()
    }

    private fun create(request: HttpRequestData, upload: Boolean): File {
        val (metadata, content) = bodyOf(request, upload)
        return create(metadata, content)
    }

    private fun create(metadata: JsonObject, content: String?): File {
        val time = now()
        val file = File(
            id = "$idPrefix-${nextId++}",
            name = metadata["name"]!!.jsonPrimitive.content,
            isFolder = metadata["mimeType"]?.jsonPrimitive?.content == "application/vnd.google-apps.folder",
            parents = metadata["parents"]?.jsonArray?.map { it.jsonPrimitive.content }?.toMutableList() ?: mutableListOf("my-drive"),
            content = content.orEmpty(),
            modifiedTime = time,
            createdTime = time,
            appProperties = metadata["appProperties"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }?.toMutableMap() ?: mutableMapOf(),
            mimeType = metadata["mimeType"]?.jsonPrimitive?.content.orEmpty(),
        )
        file.remember(metadata)
        files[file.id] = file
        return file
    }

    private fun update(file: File, request: HttpRequestData, upload: Boolean, addParent: String?, removeParent: String?) {
        val (metadata, content) = bodyOf(request, upload)
        file.remember(metadata)
        metadata["name"]?.let { file.name = it.jsonPrimitive.content }
        metadata["mimeType"]?.let { file.mimeType = it.jsonPrimitive.content }
        metadata["trashed"]?.let { file.explicitlyTrashed = it.jsonPrimitive.boolean }
        metadata["appProperties"]?.jsonObject?.forEach { (key, value) ->
            if (value is JsonNull) file.appProperties.remove(key) else file.appProperties[key] = value.jsonPrimitive.content
        }
        removeParent?.let { file.parents.remove(it) }
        addParent?.let { file.parents.add(it) }
        if (content != null) {
            file.content = content
            file.revision++
        }
        file.version++
        file.modifiedTime = now()
    }

    // The metadata, and the text of a multipart upload
    private fun bodyOf(request: HttpRequestData, upload: Boolean): Pair<JsonObject, String?> {
        val body = (request.body as TextContent).text
        if (!upload) return Json.parseToJsonElement(body).jsonObject to null
        val boundary = request.body.contentType!!.parameter("boundary")!!
        val parts = body.split("--$boundary").drop(1).dropLast(1).map { it.substringAfter("\r\n\r\n").removeSuffix("\r\n") }
        return Json.parseToJsonElement(parts[0]).jsonObject to parts[1]
    }

    private fun json(file: File): JsonObject = buildJsonObject {
        put("id", file.id)
        put("name", file.name)
        put("parents", JsonArray(file.parents.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        put("trashed", isTrashed(file))
        if (!file.isFolder) {
            put("headRevisionId", "rev-${file.id}-${file.revision}")
            put("md5Checksum", md5Hex(file.bytes ?: file.content.encodeToByteArray()))
        }
        put("version", file.version.toString())
        if (!file.isFolder) {
            put("size", (file.reportedSize ?: file.bytes?.size?.toLong() ?: file.content.encodeToByteArray().size.toLong()).toString())
        }
        if (file.thumbnailBytes != null) put("thumbnailLink", "https://lh3.googleusercontent.com/drive/thumb/${file.id}=s220")
        put("modifiedTime", file.modifiedTime.toString())
        put("createdTime", file.createdTime.toString())
        put("appProperties", buildJsonObject { file.appProperties.forEach { (key, value) -> put(key, value) } })
    }
}

// A sign-in that is always there, with the token Drive takes, until a test changes it
class FakeDriveAuth(
    var token: String = "token-1",
    startAccount: DriveAccount = DriveAccount.SignedIn("owner@example.com"),
) : DriveAuth {
    val accountState = MutableStateFlow<DriveAccount>(startAccount)
    override val account: StateFlow<DriveAccount> = accountState
    var freshToken: String? = null // what a refresh gives, null for the same token again
    var refreshes = 0

    private val secondaryMap = linkedMapOf<String, FakeDriveAuth>()
    private val secondaryAccountsState = MutableStateFlow<List<SecondaryDriveAccount>>(emptyList())
    override val secondaryAccounts: StateFlow<List<SecondaryDriveAccount>> = secondaryAccountsState

    var secondarySignInEmail: String? = null

    fun putSecondary(
        email: String,
        token: String = "token-${email.lowercase()}",
        signedIn: Boolean = true,
    ): FakeDriveAuth {
        val key = email.lowercase()
        val auth = FakeDriveAuth(
            token = token,
            startAccount = if (signedIn) DriveAccount.SignedIn(email) else DriveAccount.MustReconnect(email),
        )
        auth.signInEmail = email
        secondaryMap[key] = auth
        refreshSecondaries()
        return auth
    }

    fun refreshSecondaries() {
        secondaryAccountsState.value = secondaryMap.values.map { child ->
            val current = child.accountState.value
            val email = when (current) {
                is DriveAccount.SignedIn -> current.email
                is DriveAccount.MustReconnect -> current.email
                else -> child.signInEmail
            }
            SecondaryDriveAccount(email, current)
        }
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? {
        if (accountState.value !is DriveAccount.SignedIn) return null
        if (forceRefresh) {
            refreshes++
            freshToken?.let { token = it }
        }
        return token
    }

    var signInEmail = "owner@example.com" // the account the next sign-in picks

    override suspend fun signIn() {
        accountState.value = DriveAccount.SignedIn(signInEmail)
    }

    override suspend fun signInSecondary(): String? {
        val email = secondarySignInEmail?.takeIf { it.isNotBlank() } ?: return null
        val primary = (accountState.value as? DriveAccount.SignedIn)?.email
        if (primary != null && primary.equals(email, ignoreCase = true)) return null
        putSecondary(email)
        return email
    }

    override fun authForSecondary(email: String): DriveAuth? = secondaryMap[email.lowercase()]

    override suspend fun signOutSecondary(email: String) {
        secondaryMap.remove(email.lowercase())?.signOut()
        refreshSecondaries()
    }

    // A real sign-out first revokes the token with Google: the account still reads signed in meanwhile
    var signOutDelayMillis = 0L

    override suspend fun signOut() {
        kotlinx.coroutines.delay(signOutDelayMillis)
        accountState.value = DriveAccount.SignedOut
    }
}

fun multiAccountFakeDriveEngine(drivesByToken: Map<String, FakeDrive>): MockEngine = MockEngine { request ->
    val token = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")
    val target = drivesByToken[token] ?: drivesByToken.values.first()
    target.handleForRouter(this, request)
}
