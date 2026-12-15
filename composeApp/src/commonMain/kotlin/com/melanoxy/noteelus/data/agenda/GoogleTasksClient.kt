package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.drive.DriveException
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val TASKS_BASE_URL = "https://tasks.googleapis.com/tasks/v1"

class TasksScopeMissingException : Exception("Google Tasks scope not granted (403)")

data class GoogleTaskItem(
    val id: String,
    val title: String,
    val notes: String? = null,
    val dueIso: String? = null,
    val completed: Boolean = false,
    val updatedMs: Long = 0L,
    val deleted: Boolean = false,
    val hidden: Boolean = false,
    val parent: String? = null,
)

data class GoogleTaskDraft(
    val title: String,
    val notes: String? = null,
    val dueIso: String? = null,
    val completed: Boolean = false,
)

interface GoogleTasksApiClient {
    suspend fun listTasks(accountEmail: String, taskListId: String = "@default"): List<GoogleTaskItem>

    suspend fun insertTask(
        accountEmail: String,
        draft: GoogleTaskDraft,
        taskListId: String = "@default",
    ): GoogleTaskItem

    suspend fun patchTask(
        accountEmail: String,
        googleTaskId: String,
        draft: GoogleTaskDraft,
        taskListId: String = "@default",
    ): GoogleTaskItem

    suspend fun deleteTask(
        accountEmail: String,
        googleTaskId: String,
        taskListId: String = "@default",
    )
}

class GoogleTasksClient(
    private val http: HttpClient,
    private val auth: CalendarAuth,
) : GoogleTasksApiClient {

    override suspend fun listTasks(accountEmail: String, taskListId: String): List<GoogleTaskItem> {
        val encodedList = taskListId.encodeURLPathPart()
        val url = "$TASKS_BASE_URL/lists/$encodedList/tasks"
        val result = mutableListOf<GoogleTaskItem>()
        var pageToken: String? = null
        do {
            val body = authorizedCall(accountEmail, HttpMethod.Get, url) {
                parameter("showCompleted", "true")
                parameter("showHidden", "true")
                parameter("showDeleted", "true")
                parameter("maxResults", "100")
                if (pageToken != null) parameter("pageToken", pageToken)
            }
            val parsed = tasksJson.decodeFromString<TasksListResponse>(body)
            parsed.items.mapNotNullTo(result, ::parseTaskItem)
            pageToken = parsed.nextPageToken
        } while (pageToken != null)
        return result
    }

    override suspend fun insertTask(
        accountEmail: String,
        draft: GoogleTaskDraft,
        taskListId: String,
    ): GoogleTaskItem {
        val encodedList = taskListId.encodeURLPathPart()
        val url = "$TASKS_BASE_URL/lists/$encodedList/tasks"
        val payload = buildJsonObject {
            put("title", draft.title.trim())
            draft.notes?.trim()?.takeIf { it.isNotEmpty() }?.let { put("notes", it) }
            draft.dueIso?.takeIf { it.isNotBlank() }?.let { put("due", "${it}T00:00:00.000Z") }
            put("status", if (draft.completed) "completed" else "needsAction")
        }
        val body = authorizedCall(accountEmail, HttpMethod.Post, url, payload.toString())
        val parsed = tasksJson.decodeFromString<GoogleTaskApiItem>(body)
        return parseTaskItem(parsed)
            ?: GoogleTaskItem(
                id = parsed.id,
                title = draft.title.trim(),
                notes = draft.notes?.trim()?.takeIf { it.isNotEmpty() },
                dueIso = draft.dueIso,
                completed = draft.completed,
            )
    }

    override suspend fun patchTask(
        accountEmail: String,
        googleTaskId: String,
        draft: GoogleTaskDraft,
        taskListId: String,
    ): GoogleTaskItem {
        val encodedList = taskListId.encodeURLPathPart()
        val encodedId = googleTaskId.encodeURLPathPart()
        val url = "$TASKS_BASE_URL/lists/$encodedList/tasks/$encodedId"
        val payload = buildJsonObject {
            put("title", draft.title.trim())
            val cleanNotes = draft.notes?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanNotes != null) put("notes", cleanNotes) else put("notes", JsonNull)
            val cleanDue = draft.dueIso?.takeIf { it.isNotBlank() }
            if (cleanDue != null) put("due", "${cleanDue}T00:00:00.000Z") else put("due", JsonNull)
            put("status", if (draft.completed) "completed" else "needsAction")
            if (!draft.completed) put("completed", JsonNull)
        }
        val body = authorizedCall(accountEmail, HttpMethod.Patch, url, payload.toString())
        val parsed = tasksJson.decodeFromString<GoogleTaskApiItem>(body)
        return parseTaskItem(parsed)
            ?: GoogleTaskItem(
                id = parsed.id.ifBlank { googleTaskId },
                title = draft.title.trim(),
                notes = draft.notes?.trim()?.takeIf { it.isNotEmpty() },
                dueIso = draft.dueIso,
                completed = draft.completed,
            )
    }

    override suspend fun deleteTask(accountEmail: String, googleTaskId: String, taskListId: String) {
        val encodedList = taskListId.encodeURLPathPart()
        val encodedId = googleTaskId.encodeURLPathPart()
        val url = "$TASKS_BASE_URL/lists/$encodedList/tasks/$encodedId"
        try {
            authorizedCall(accountEmail, HttpMethod.Delete, url)
        } catch (e: DriveException.Http) {
            if (e.status == 404 || e.status == 410) return
            throw e
        }
    }

    private suspend fun authorizedCall(
        accountEmail: String,
        method: HttpMethod,
        url: String,
        jsonBody: String? = null,
        configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): String {
        var token = auth.accessToken(accountEmail, forceRefresh = false)
            ?: throw DriveException.Http(401, "tasks_not_connected")
        repeat(2) { attempt ->
            val response = try {
                http.request(url) {
                    this.method = method
                    header(HttpHeaders.Authorization, "Bearer $token")
                    if (jsonBody != null) {
                        setBody(TextContent(jsonBody, ContentType.Application.Json))
                    }
                    configure()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                throw DriveException.Offline()
            }

            val status = response.status.value
            if (status in 200..299) {
                return if (status == 204) "" else response.bodyAsText()
            }
            if (status == 401 && attempt == 0) {
                token = auth.accessToken(accountEmail, forceRefresh = true)
                    ?: throw DriveException.Http(401, "tasks_reauth_required")
                return@repeat
            }
            if (status == 403) {
                val errorBody = runCatching { response.bodyAsText() }.getOrDefault("")
                if (isInsufficientScope403(errorBody)) {
                    throw TasksScopeMissingException()
                }
                throw DriveException.Http(403, parseGoogleErrorDetail(errorBody))
            }
            throw DriveException.Http(status, null)
        }
        throw DriveException.Http(401, "tasks_unauthorized")
    }

    private fun parseTaskItem(item: GoogleTaskApiItem): GoogleTaskItem? {
        if (item.id.isBlank()) return null
        val dueIso = item.due?.takeIf { it.length >= 10 }?.let { AgendaDate.parse(it.substring(0, 10))?.toIso() }
        val updatedMs = item.updated?.let(AgendaDate::parseRfc3339EpochMillis) ?: 0L
        return GoogleTaskItem(
            id = item.id,
            title = item.title.orEmpty(),
            notes = item.notes,
            dueIso = dueIso,
            completed = item.status == "completed",
            updatedMs = updatedMs,
            deleted = item.deleted == true,
            hidden = item.hidden == true,
            parent = item.parent,
        )
    }
}

private val tasksJson = Json { ignoreUnknownKeys = true }

internal fun isInsufficientScope403(body: String): Boolean =
    body.contains("insufficientPermissions", ignoreCase = true) ||
        body.contains("ACCESS_TOKEN_SCOPE_INSUFFICIENT", ignoreCase = true) ||
        body.contains("Insufficient Permission", ignoreCase = true) ||
        body.contains("insufficient_scope", ignoreCase = true)

internal fun parseGoogleErrorDetail(body: String): String? {
    val err = runCatching { tasksJson.decodeFromString<GoogleApiErrorEnvelope>(body).error }.getOrNull() ?: return null
    val reason = err.errors.firstOrNull()?.reason?.takeIf { it.isNotBlank() }
    val msg = err.message?.takeIf { it.isNotBlank() }
    return when {
        reason != null && msg != null -> "$reason: $msg"
        msg != null -> msg
        else -> reason
    }
}

@Serializable
private class GoogleApiErrorEnvelope(
    val error: GoogleApiErrorBody? = null,
)

@Serializable
private class GoogleApiErrorBody(
    val message: String? = null,
    val errors: List<GoogleApiErrorItem> = emptyList(),
)

@Serializable
private class GoogleApiErrorItem(
    val reason: String? = null,
)

@Serializable
private class TasksListResponse(
    val items: List<GoogleTaskApiItem> = emptyList(),
    val nextPageToken: String? = null,
)

@Serializable
private class GoogleTaskApiItem(
    val id: String = "",
    val title: String? = null,
    val notes: String? = null,
    val due: String? = null,
    val status: String? = null,
    val updated: String? = null,
    val deleted: Boolean? = null,
    val hidden: Boolean? = null,
    val parent: String? = null,
)
