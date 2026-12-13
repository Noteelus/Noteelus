package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.services.localTimeZoneId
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val CALENDAR_BASE_URL = "https://www.googleapis.com/calendar/v3"

data class GoogleCalendarInfo(
    val id: String,
    val summary: String,
    val primary: Boolean = false,
    val colorHex: String? = null,
    val writable: Boolean = false,
)

data class GoogleCalendarEvent(
    val id: String,
    val calendarId: String,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val allDay: Boolean,
    val timeZone: String = "UTC",
    val location: String? = null,
    val etag: String? = null,
    val recurrenceRule: String? = null,
    val cancelled: Boolean = false,
)

enum class AgendaEventRecurrence(val rrule: String?) {
    None(null),
    Daily("RRULE:FREQ=DAILY"),
    Weekdays("RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"),
    Weekly("RRULE:FREQ=WEEKLY"),
    Monthly("RRULE:FREQ=MONTHLY"),
    Yearly("RRULE:FREQ=YEARLY");

    companion object {
        fun fromRrule(rrule: String?): AgendaEventRecurrence =
            entries.firstOrNull { it.rrule != null && it.rrule.equals(rrule?.trim(), ignoreCase = true) }
                ?: when {
                    rrule == null -> None
                    rrule.contains("FREQ=DAILY", ignoreCase = true) -> Daily
                    rrule.contains("BYDAY=MO,TU,WE,TH,FR", ignoreCase = true) -> Weekdays
                    rrule.contains("FREQ=WEEKLY", ignoreCase = true) -> Weekly
                    rrule.contains("FREQ=MONTHLY", ignoreCase = true) -> Monthly
                    rrule.contains("FREQ=YEARLY", ignoreCase = true) -> Yearly
                    else -> None
                }
    }
}

data class GoogleCalendarEventDraft(
    val title: String,
    val dateIso: String,
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val endHour: Int = 10,
    val endMinute: Int = 0,
    val allDay: Boolean = false,
    val location: String? = null,
    val recurrence: AgendaEventRecurrence = AgendaEventRecurrence.None,
)

data class CalendarEventsPage(
    val events: List<GoogleCalendarEvent>,
    val nextSyncToken: String? = null,
)

class SyncTokenExpiredException : Exception("Google Calendar syncToken expired (410)")

interface CalendarApiClient {
    suspend fun listCalendars(accountEmail: String): List<GoogleCalendarInfo>

    suspend fun listEvents(
        accountEmail: String,
        calendarId: String,
        timeMinMs: Long,
        timeMaxMs: Long,
        syncToken: String? = null,
    ): CalendarEventsPage

    suspend fun upsertEvent(
        accountEmail: String,
        calendarId: String,
        existingEventId: String?,
        draft: GoogleCalendarEventDraft,
    ): GoogleCalendarEvent

    suspend fun deleteEvent(
        accountEmail: String,
        calendarId: String,
        eventId: String,
    )
}

class GoogleCalendarClient(
    private val http: HttpClient,
    private val auth: CalendarAuth,
) : CalendarApiClient {

    override suspend fun listCalendars(accountEmail: String): List<GoogleCalendarInfo> {
        val result = mutableListOf<GoogleCalendarInfo>()
        var pageToken: String? = null
        do {
            val body = authorizedCall(accountEmail, HttpMethod.Get, "$CALENDAR_BASE_URL/users/me/calendarList") {
                if (pageToken != null) parameter("pageToken", pageToken)
            }
            val parsed = calJson.decodeFromString<CalendarListResponse>(body)
            parsed.items.forEach { item ->
                val writable = item.accessRole == "owner" || item.accessRole == "writer"
                result += GoogleCalendarInfo(
                    id = item.id,
                    summary = item.summaryOverride ?: item.summary.ifBlank { item.id },
                    primary = item.primary == true,
                    colorHex = item.backgroundColor,
                    writable = writable,
                )
            }
            pageToken = parsed.nextPageToken
        } while (pageToken != null)
        return result
    }

    override suspend fun listEvents(
        accountEmail: String,
        calendarId: String,
        timeMinMs: Long,
        timeMaxMs: Long,
        syncToken: String?,
    ): CalendarEventsPage {
        val encodedCal = calendarId.encodeURLPathPart()
        val url = "$CALENDAR_BASE_URL/calendars/$encodedCal/events"
        val events = mutableListOf<GoogleCalendarEvent>()
        var pageToken: String? = null
        var nextSyncToken: String? = null
        do {
            val body = authorizedCall(accountEmail, HttpMethod.Get, url) {
                parameter("singleEvents", "true")
                parameter("maxResults", "250")
                if (syncToken != null && pageToken == null) {
                    parameter("syncToken", syncToken)
                } else if (syncToken == null) {
                    parameter("timeMin", AgendaDate.formatRfc3339Utc(timeMinMs))
                    parameter("timeMax", AgendaDate.formatRfc3339Utc(timeMaxMs))
                }
                if (pageToken != null) parameter("pageToken", pageToken)
            }
            val parsed = calJson.decodeFromString<EventsListResponse>(body)
            parsed.items.forEach { item ->
                parseEventItem(calendarId, item)?.let(events::add)
            }
            pageToken = parsed.nextPageToken
            if (pageToken == null) nextSyncToken = parsed.nextSyncToken
        } while (pageToken != null)
        return CalendarEventsPage(events = events, nextSyncToken = nextSyncToken)
    }

    override suspend fun upsertEvent(
        accountEmail: String,
        calendarId: String,
        existingEventId: String?,
        draft: GoogleCalendarEventDraft,
    ): GoogleCalendarEvent {
        val encodedCal = calendarId.encodeURLPathPart()
        val date = AgendaDate.parse(draft.dateIso) ?: error("Invalid dateIso: ${draft.dateIso}")
        val payload = buildJsonObject {
            put("summary", draft.title.trim())
            if (!draft.location.isNullOrBlank()) put("location", draft.location.trim())
            if (draft.allDay) {
                put("start", buildJsonObject { put("date", date.toIso()) })
                put("end", buildJsonObject { put("date", date.plusDays(1).toIso()) })
            } else {
                val startMs = date.toLocalEpochMillis(draft.startHour, draft.startMinute)
                var endMs = date.toLocalEpochMillis(draft.endHour, draft.endMinute)
                if (endMs <= startMs) endMs = startMs + 3_600_000L
                val tz = localTimeZoneId()
                put("start", buildJsonObject {
                    put("dateTime", AgendaDate.formatRfc3339Utc(startMs))
                    put("timeZone", tz)
                })
                put("end", buildJsonObject {
                    put("dateTime", AgendaDate.formatRfc3339Utc(endMs))
                    put("timeZone", tz)
                })
            }
            draft.recurrence.rrule?.let { rule ->
                put("recurrence", buildJsonArray { add(JsonPrimitive(rule)) })
            }
        }
        val (method, url) = if (existingEventId != null && !existingEventId.startsWith("local:")) {
            HttpMethod.Patch to "$CALENDAR_BASE_URL/calendars/$encodedCal/events/${existingEventId.encodeURLPathPart()}"
        } else {
            HttpMethod.Post to "$CALENDAR_BASE_URL/calendars/$encodedCal/events"
        }
        val body = authorizedCall(accountEmail, method, url, payload.toString())
        val parsed = calJson.decodeFromString<EventItem>(body)
        return parseEventItem(calendarId, parsed)
            ?: GoogleCalendarEvent(
                id = parsed.id,
                calendarId = calendarId,
                title = draft.title,
                startEpochMs = date.toLocalEpochMillis(draft.startHour, draft.startMinute),
                endEpochMs = date.toLocalEpochMillis(draft.endHour, draft.endMinute),
                allDay = draft.allDay,
            )
    }

    override suspend fun deleteEvent(accountEmail: String, calendarId: String, eventId: String) {
        if (eventId.startsWith("local:")) return
        val encodedCal = calendarId.encodeURLPathPart()
        val encodedEv = eventId.encodeURLPathPart()
        authorizedCall(accountEmail, HttpMethod.Delete, "$CALENDAR_BASE_URL/calendars/$encodedCal/events/$encodedEv")
    }

    private suspend fun authorizedCall(
        accountEmail: String,
        method: HttpMethod,
        url: String,
        jsonBody: String? = null,
        configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): String {
        var token = auth.accessToken(accountEmail, forceRefresh = false)
            ?: throw DriveException.Http(401, "calendar_not_connected")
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
                    ?: throw DriveException.Http(401, "calendar_reauth_required")
                return@repeat
            }
            if (status == 410) throw SyncTokenExpiredException()
            throw DriveException.Http(status, null)
        }
        throw DriveException.Http(401, "calendar_unauthorized")
    }

    private fun parseEventItem(calendarId: String, item: EventItem): GoogleCalendarEvent? {
        if (item.id.isBlank()) return null
        if (item.status == "cancelled") {
            return GoogleCalendarEvent(
                id = item.id,
                calendarId = calendarId,
                title = item.summary.orEmpty(),
                startEpochMs = 0L,
                endEpochMs = 0L,
                allDay = false,
                cancelled = true,
            )
        }
        val start = item.start ?: return null
        val end = item.end ?: start
        val allDay = start.date != null && start.dateTime == null
        val startMs: Long
        val endMs: Long
        if (allDay) {
            val sDate = AgendaDate.parse(start.date) ?: return null
            val eDate = AgendaDate.parse(end.date) ?: sDate.plusDays(1)
            startMs = sDate.toEpochDay() * 86_400_000L
            endMs = eDate.toEpochDay() * 86_400_000L
        } else {
            startMs = start.dateTime?.let(AgendaDate::parseRfc3339EpochMillis) ?: return null
            endMs = end.dateTime?.let(AgendaDate::parseRfc3339EpochMillis) ?: (startMs + 3_600_000L)
        }
        return GoogleCalendarEvent(
            id = item.id,
            calendarId = calendarId,
            title = item.summary.orEmpty().ifBlank { "(Sans titre)" },
            startEpochMs = startMs,
            endEpochMs = endMs,
            allDay = allDay,
            timeZone = start.timeZone ?: "UTC",
            location = item.location,
            etag = item.etag,
            recurrenceRule = item.recurrence?.firstOrNull(),
            cancelled = false,
        )
    }
}

private val calJson = Json { ignoreUnknownKeys = true }

/** Resolves the Google email of a Calendar OAuth token via calendarList/primary (no Drive scope required). */
suspend fun calendarAccountEmail(http: HttpClient, accessToken: String): String? = try {
    val response = http.request("$CALENDAR_BASE_URL/users/me/calendarList/primary") {
        method = HttpMethod.Get
        header(HttpHeaders.Authorization, "Bearer $accessToken")
        parameter("fields", "id")
    }
    if (response.status.value !in 200..299) null
    else calJson.decodeFromString<CalendarListItem>(response.bodyAsText()).id.takeIf { it.contains('@') }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

@Serializable
private class CalendarListResponse(
    val items: List<CalendarListItem> = emptyList(),
    val nextPageToken: String? = null,
)

@Serializable
private class CalendarListItem(
    val id: String = "",
    val summary: String = "",
    val summaryOverride: String? = null,
    val primary: Boolean? = null,
    val backgroundColor: String? = null,
    val accessRole: String? = null,
)

@Serializable
private class EventsListResponse(
    val items: List<EventItem> = emptyList(),
    val nextPageToken: String? = null,
    val nextSyncToken: String? = null,
)

@Serializable
private class EventItem(
    val id: String = "",
    val status: String? = null,
    val summary: String? = null,
    val location: String? = null,
    val etag: String? = null,
    val recurrence: List<String>? = null,
    val start: EventDateTime? = null,
    val end: EventDateTime? = null,
)

@Serializable
private class EventDateTime(
    val date: String? = null,
    val dateTime: String? = null,
    val timeZone: String? = null,
)
