package com.melanoxy.noteelus.data.drive

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodeURLQueryComponent
import io.ktor.http.takeFrom
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.io.readByteArray

sealed interface PublicDownloadOutcome<out T> {
    data class Ok<T>(val value: T) : PublicDownloadOutcome<T>
    data object NotFoundOrPrivate : PublicDownloadOutcome<Nothing>
    data object Offline : PublicDownloadOutcome<Nothing>
    data class Failed(val reason: String) : PublicDownloadOutcome<Nothing>
}

private const val MAX_REDIRECTS = 5
private const val PUBLIC_TIMEOUT_MILLIS = 60_000L
private const val STREAM_TIMEOUT_MILLIS = 15 * 60_000L
private const val MAX_PUBLIC_TEXT_BYTES = 16L * 1024 * 1024 + 1
private val SAFE_DRIVE_FILE_ID = Regex("^[A-Za-z0-9_-]{10,128}$")
private val VIRUS_UUID_REGEX = Regex("""name="uuid"\s+value="([^"]+)"""")

// Unauthenticated downloader for Google Drive public "anyone with the link" files.
// Requires zero OAuth scopes, zero API keys, and zero server infrastructure.
class PublicDriveDownloader(private val http: HttpClient) {

    suspend fun downloadText(fileId: String): PublicDownloadOutcome<String> {
        return fetch(fileId, PUBLIC_TIMEOUT_MILLIS) { response ->
            val channel = response.bodyAsChannel()
            val bytes = channel.readRemaining(MAX_PUBLIC_TEXT_BYTES).readByteArray()
            channel.cancel(null)
            if (bytes.size.toLong() >= MAX_PUBLIC_TEXT_BYTES) {
                throw IllegalStateException("response_too_large")
            }
            bytes.decodeToString()
        }
    }

    suspend fun downloadTo(fileId: String, write: suspend (ByteReadChannel) -> Unit): PublicDownloadOutcome<Unit> {
        return fetch(fileId, STREAM_TIMEOUT_MILLIS) { response -> write(response.bodyAsChannel()) }
    }

    private suspend fun <T> fetch(
        fileId: String,
        timeoutMillis: Long,
        read: suspend (HttpResponse) -> T,
    ): PublicDownloadOutcome<T> {
        val safeId = fileId.trim()
        if (!SAFE_DRIVE_FILE_ID.matches(safeId)) {
            return PublicDownloadOutcome.Failed("invalid_file_id")
        }
        val webApiKey = platformPublicDriveApiKey()
        val initialUrl = if (webApiKey.isNotEmpty()) {
            "https://www.googleapis.com/drive/v3/files/$safeId?alt=media&supportsAllDrives=true&key=$webApiKey"
        } else {
            "https://drive.google.com/uc?export=download&id=$safeId"
        }
        return try {
            fetchUrl(safeId, initialUrl, timeoutMillis, allowHtmlConfirmRetry = webApiKey.isEmpty(), read = read)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            PublicDownloadOutcome.Offline
        } catch (e: Exception) {
            PublicDownloadOutcome.Failed(e::class.simpleName ?: "error")
        }
    }

    private suspend fun <T> fetchUrl(
        fileId: String,
        startUrl: String,
        timeoutMillis: Long,
        allowHtmlConfirmRetry: Boolean,
        read: suspend (HttpResponse) -> T,
    ): PublicDownloadOutcome<T> {
        var currentUrl = startUrl
        for (hop in 0..MAX_REDIRECTS) {
            var redirectTarget: String? = null
            var htmlConfirmUrl: String? = null
            var terminalOutcome: PublicDownloadOutcome<T>? = null

            http.prepareRequest {
                method = HttpMethod.Get
                url.takeFrom(currentUrl)
                timeout { requestTimeoutMillis = timeoutMillis }
            }.execute { response ->
                val status = response.status.value
                when {
                    status in 300..399 -> {
                        val location = response.headers[HttpHeaders.Location]
                        val resolved = resolveAllowedGoogleRedirect(currentUrl, location)
                        if (resolved == null) {
                            val redirectHost = runCatching {
                                location?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                                    if (raw.startsWith("https://") || raw.startsWith("http://")) Url(raw).host.lowercase()
                                    else null
                                }
                            }.getOrNull()
                            terminalOutcome = if (redirectHost == "accounts.google.com") {
                                PublicDownloadOutcome.NotFoundOrPrivate
                            } else {
                                PublicDownloadOutcome.Failed("disallowed_redirect")
                            }
                        } else {
                            redirectTarget = resolved
                        }
                    }
                    status == 404 -> {
                        terminalOutcome = PublicDownloadOutcome.NotFoundOrPrivate
                    }
                    status == 401 || status == 403 -> {
                        terminalOutcome = PublicDownloadOutcome.Failed("http_$status")
                    }
                    status in 200..299 -> {
                        val contentType = response.headers[HttpHeaders.ContentType]?.lowercase().orEmpty()
                        if (contentType.startsWith("text/html")) {
                            val html = response.bodyAsText()
                            if (allowHtmlConfirmRetry && ("drive.usercontent.google.com/download" in html || "confirm=" in html)) {
                                val uuid = VIRUS_UUID_REGEX.find(html)?.groupValues?.getOrNull(1)
                                val base = "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
                                htmlConfirmUrl = if (uuid != null) "$base&uuid=${uuid.encodeURLQueryComponent()}" else base
                            } else if ("accounts.google.com" in html || "ServiceLogin" in html) {
                                terminalOutcome = PublicDownloadOutcome.NotFoundOrPrivate
                            } else {
                                terminalOutcome = PublicDownloadOutcome.Failed("unexpected_html")
                            }
                        } else {
                            terminalOutcome = PublicDownloadOutcome.Ok(read(response))
                        }
                    }
                    else -> {
                        terminalOutcome = PublicDownloadOutcome.Failed("http_$status")
                    }
                }
            }

            terminalOutcome?.let { return it }
            if (htmlConfirmUrl != null) {
                return fetchUrl(fileId, htmlConfirmUrl!!, timeoutMillis, allowHtmlConfirmRetry = false, read = read)
            }
            if (redirectTarget != null) {
                currentUrl = redirectTarget!!
                continue
            }
            return PublicDownloadOutcome.Failed("empty_response")
        }
        return PublicDownloadOutcome.Failed("too_many_redirects")
    }

    private fun resolveAllowedGoogleRedirect(baseUrl: String, location: String?): String? {
        if (location.isNullOrBlank()) return null
        val target = runCatching {
            if (location.startsWith("https://") || location.startsWith("http://")) {
                Url(location)
            } else {
                val base = Url(baseUrl)
                val suffix = if (location.startsWith("/")) location else "/$location"
                Url("${base.protocol.name}://${base.host}$suffix")
            }
        }.getOrNull() ?: return null
        if (target.protocol != URLProtocol.HTTPS) return null
        val host = target.host.lowercase()
        val allowed = host == "drive.google.com" ||
            host == "docs.google.com" ||
            host == "drive.usercontent.google.com" ||
            host.endsWith(".googleusercontent.com")
        return if (allowed) target.toString() else null
    }
}
