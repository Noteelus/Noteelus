package com.melanoxy.noteelus.data.drive

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The legacy scope for app-created files only, still accepted for already-signed-in tokens.
const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

// The Drive scope requested for new sign-ins so users can connect & collaborate on shared
// Notes/Folders/Containers created by another Noteelus user.
const val DRIVE_FULL_SCOPE = "https://www.googleapis.com/auth/drive"

fun hasDriveSyncScope(scopes: Collection<String>): Boolean =
    DRIVE_FULL_SCOPE in scopes || DRIVE_FILE_SCOPE in scopes

private const val ABOUT_URL = "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)"

// The address of the account a token is for, read from Drive itself: drive.file gives no profile, and
// asking for the email scope too would show one more line on the consent screen. Null when Drive
// does not say; no network throws DriveException.Offline
suspend fun driveAccountEmail(http: HttpClient, accessToken: String): String? {
    val (status, body) = try {
        val response = http.get(ABOUT_URL) { header(HttpHeaders.Authorization, "Bearer $accessToken") }
        response.status.value to response.bodyAsText()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IOException) {
        throw DriveException.Offline()
    }
    if (status !in 200..299) return null
    return try {
        aboutJson.decodeFromString<AboutJson>(body).user?.emailAddress?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

private val aboutJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class AboutJson(val user: AboutUserJson? = null)

@Serializable
private data class AboutUserJson(val emailAddress: String? = null)
