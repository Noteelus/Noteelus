package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.drive.sha256Hex
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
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

internal const val NOTEELUS_EXT_KIND_KEY = "noteelusKind"
internal const val NOTEELUS_EXT_KIND_TASK_REMINDER = "task_reminder"
internal const val NOTEELUS_EXT_TASK_KEY = "noteelusTaskKey"
internal const val NOTEELUS_EXT_REMIND_KEY = "noteelusRemind"

/**
 * Deterministic Google Calendar v3 event ID (RFC 2938 base32hex `[a-v0-9]`, 36 chars)
 * for a Noteelus shadow task-reminder event, preventing concurrent multi-device duplicates.
 */
internal fun deterministicTaskReminderEventId(taskKey: String): String =
    "ntls" + sha256Hex("noteelus:task_reminder:$taskKey").take(32)
private const val GOOGLE_CALENDAR_MAX_REMINDER_MINUTES = 40_320
private const val GOOGLE_CALENDAR_MAX_REMINDER_OVERRIDES = 5
private const val ALL_DAY_BEFORE_0900_MINUTES = 900 // 15h before 00:00 of start.date (= J-1 at 09:00)
private const val DAY_BEFORE_MINUTES = 1_440 // 24h before timed event start

enum class GoogleCalendarReminderMethod(val wire: String) {
    Popup("popup"),
    Email("email"),
}

data class GoogleCalendarReminder(
    val method: GoogleCalendarReminderMethod,
    val minutes: Int,
)

/**
 * Default Google Calendar reminder overrides (notification + email, 1 day before and same day).
 * - All-day events: Google Calendar counts minutes backwards from 00:00 of start.date (non-negative only):
 *   900 min = 09:00 the day before (J-1), 0 min = 00:00 the same day (Jour J).
 * - Timed events: 1440 min (24h before) and min(60, minutesSinceMidnight) (1h before, clamped on same day).
 */
fun defaultGoogleCalendarReminders(
    allDay: Boolean,
    startHour: Int = 9,
    startMinute: Int = 0,
): List<GoogleCalendarReminder> {
    val (dayBeforeMin, sameDayMin) = if (allDay) {
        ALL_DAY_BEFORE_0900_MINUTES to 0
    } else {
        val minutesSinceMidnight = (startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)).coerceAtLeast(0)
        DAY_BEFORE_MINUTES to minOf(60, minutesSinceMidnight)
    }
    return listOf(
        GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, dayBeforeMin),
        GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, dayBeforeMin),
        GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, sameDayMin),
        GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, sameDayMin),
    ).distinctBy { it.method to it.minutes }
}

data class GoogleCalendarTaskReminderEvent(
    val eventId: String,
    val calendarId: String,
    val taskKey: String,
    val title: String,
    val dateIso: String,
    val hasDefaultReminders: Boolean = false,
)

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
    /** Explicit opt-in/out flag synced via `extendedProperties.private.noteelusRemind` (null = external/legacy event). */
    val noteelusRemindersEnabled: Boolean? = null,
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
    /**
     * Explicit Google Calendar reminder overrides.
     * - `null`: omit `reminders` on PATCH (preserve existing event reminders), or let sync service attach defaults on create.
     * - non-empty: sets `reminders = { useDefault: false, overrides: [...] }`.
     * - empty list: explicitly disables reminders (`useDefault: false, overrides: []`).
     */
    val reminders: List<GoogleCalendarReminder>? = null,
    /** Marks event as "Free" (`transparency = "transparent"`) so shadow task reminders never block availability. */
    val transparent: Boolean = false,
    /** Private metadata written to `extendedProperties.private` (used to tag shadow task-reminder events). */
    val privateExtendedProperties: Map<String, String> = emptyMap(),
    /** Optional inclusive end date (`YYYY-MM-DD`) for multi-day events. Null defaults to [dateIso]. */
    val endDateIso: String? = null,
    /** Optional deterministic base32hex event ID used on POST (falls back to PATCH on HTTP 409). */
    val deterministicEventId: String? = null,
    /** Explicit Noteelus reminder opt-in for this event (null = inherit existing on edit, or default on create). */
    val remindersEnabled: Boolean? = null,
) {
    fun resolvedEndDate(startDate: AgendaDate): AgendaDate {
        val parsed = AgendaDate.parse(endDateIso)
        return if (parsed != null && parsed >= startDate) parsed else startDate
    }
}

/**
 * Returns the inclusive `(startDate, endDate)` span of a cached calendar event,
 * safely handling UTC midnight-to-midnight exclusive end dates on all-day events.
 */
fun AgendaCalendarEventCacheEntity.inclusiveDateSpan(): Pair<AgendaDate, AgendaDate> {
    return if (allDay) {
        val start = AgendaDate.fromEpochDay(startEpochMs / 86_400_000L)
        val exclusiveEnd = AgendaDate.fromEpochDay(endEpochMs / 86_400_000L)
        val inclusiveEnd = exclusiveEnd.minusDays(1)
        start to if (inclusiveEnd >= start) inclusiveEnd else start
    } else {
        val start = AgendaDate.fromEpochMillisToLocalDateTime(startEpochMs).date
        val rawEnd = AgendaDate.fromEpochMillisToLocalDateTime(endEpochMs).date
        start to if (rawEnd >= start) rawEnd else start
    }
}

fun AgendaCalendarEventCacheEntity.spanDayCount(): Int {
    val (start, end) = inclusiveDateSpan()
    return (end.toEpochDay() - start.toEpochDay() + 1L).toInt().coerceAtLeast(1)
}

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

    suspend fun listTaskReminderEvents(
        accountEmail: String,
        calendarId: String,
    ): List<GoogleCalendarTaskReminderEvent> = emptyList()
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

    override suspend fun listTaskReminderEvents(
        accountEmail: String,
        calendarId: String,
    ): List<GoogleCalendarTaskReminderEvent> {
        val encodedCal = calendarId.encodeURLPathPart()
        val url = "$CALENDAR_BASE_URL/calendars/$encodedCal/events"
        val result = mutableListOf<GoogleCalendarTaskReminderEvent>()
        var pageToken: String? = null
        do {
            val body = authorizedCall(accountEmail, HttpMethod.Get, url) {
                parameter("privateExtendedProperty", "$NOTEELUS_EXT_KIND_KEY=$NOTEELUS_EXT_KIND_TASK_REMINDER")
                parameter("showDeleted", "false")
                parameter("singleEvents", "false")
                parameter("maxResults", "250")
                if (pageToken != null) parameter("pageToken", pageToken)
            }
            val parsed = calJson.decodeFromString<EventsListResponse>(body)
            parsed.items.forEach { item ->
                parseTaskReminderItem(calendarId, item)?.let(result::add)
            }
            pageToken = parsed.nextPageToken
        } while (pageToken != null)
        return result
    }

    override suspend fun upsertEvent(
        accountEmail: String,
        calendarId: String,
        existingEventId: String?,
        draft: GoogleCalendarEventDraft,
    ): GoogleCalendarEvent {
        val encodedCal = calendarId.encodeURLPathPart()
        val date = AgendaDate.parse(draft.dateIso) ?: error("Invalid dateIso: ${draft.dateIso}")
        val endDate = draft.resolvedEndDate(date)
        val isPatch = existingEventId != null && !existingEventId.startsWith("local:")
        val deterministicId = draft.deterministicEventId?.takeIf { it.isNotBlank() && !isPatch }
        val body = if (isPatch) {
            val payload = buildEventPayloadJson(draft, includeId = false, forceConfirmedStatus = false)
            authorizedCall(
                accountEmail,
                HttpMethod.Patch,
                "$CALENDAR_BASE_URL/calendars/$encodedCal/events/${existingEventId.encodeURLPathPart()}",
                payload,
            )
        } else if (deterministicId != null) {
            val postPayload = buildEventPayloadJson(draft, includeId = true, forceConfirmedStatus = false)
            try {
                authorizedCall(
                    accountEmail,
                    HttpMethod.Post,
                    "$CALENDAR_BASE_URL/calendars/$encodedCal/events",
                    postPayload,
                )
            } catch (e: DriveException.Http) {
                if (e.status != 409) throw e
                // Event ID already exists (concurrent device create or previously cancelled tombstone): revive/update it.
                val patchPayload = buildEventPayloadJson(draft, includeId = false, forceConfirmedStatus = true)
                authorizedCall(
                    accountEmail,
                    HttpMethod.Patch,
                    "$CALENDAR_BASE_URL/calendars/$encodedCal/events/${deterministicId.encodeURLPathPart()}",
                    patchPayload,
                )
            }
        } else {
            val payload = buildEventPayloadJson(draft, includeId = false, forceConfirmedStatus = false)
            authorizedCall(accountEmail, HttpMethod.Post, "$CALENDAR_BASE_URL/calendars/$encodedCal/events", payload)
        }
        val parsed = calJson.decodeFromString<EventItem>(body)
        return parseEventItem(calendarId, parsed)
            ?: GoogleCalendarEvent(
                id = parsed.id,
                calendarId = calendarId,
                title = draft.title,
                startEpochMs = if (draft.allDay) date.toEpochDay() * 86_400_000L else date.toLocalEpochMillis(draft.startHour, draft.startMinute),
                endEpochMs = if (draft.allDay) endDate.plusDays(1).toEpochDay() * 86_400_000L else endDate.toLocalEpochMillis(draft.endHour, draft.endMinute),
                allDay = draft.allDay,
            )
    }

    override suspend fun deleteEvent(accountEmail: String, calendarId: String, eventId: String) {
        if (eventId.startsWith("local:")) return
        val encodedCal = calendarId.encodeURLPathPart()
        val encodedEv = eventId.encodeURLPathPart()
        try {
            authorizedCall(accountEmail, HttpMethod.Delete, "$CALENDAR_BASE_URL/calendars/$encodedCal/events/$encodedEv")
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

    private fun parseEventItem(calendarId: String, item: EventItem): GoogleCalendarEvent? =
        parseGoogleCalendarEventItem(calendarId, item)
}

internal fun buildEventPayloadJson(
    draft: GoogleCalendarEventDraft,
    includeId: Boolean = false,
    forceConfirmedStatus: Boolean = false,
): String {
    val date = AgendaDate.parse(draft.dateIso) ?: error("Invalid dateIso: ${draft.dateIso}")
    val endDate = draft.resolvedEndDate(date)
    val payload = buildJsonObject {
        if (includeId && !draft.deterministicEventId.isNullOrBlank()) {
            put("id", draft.deterministicEventId)
        }
        if (forceConfirmedStatus) {
            put("status", "confirmed")
        }
        put("summary", draft.title.trim())
        if (!draft.location.isNullOrBlank()) put("location", draft.location.trim())
        if (draft.allDay) {
            put("start", buildJsonObject { put("date", date.toIso()) })
            put("end", buildJsonObject { put("date", endDate.plusDays(1).toIso()) })
        } else {
            val startMs = date.toLocalEpochMillis(draft.startHour, draft.startMinute)
            var endMs = endDate.toLocalEpochMillis(draft.endHour, draft.endMinute)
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
        if (draft.transparent) {
            put("transparency", "transparent")
        }
        if (draft.reminders != null) {
            val sanitized = draft.reminders
                .map { it.copy(minutes = it.minutes.coerceIn(0, GOOGLE_CALENDAR_MAX_REMINDER_MINUTES)) }
                .distinctBy { it.method to it.minutes }
                .take(GOOGLE_CALENDAR_MAX_REMINDER_OVERRIDES)
            put(
                "reminders",
                buildJsonObject {
                    put("useDefault", false)
                    put(
                        "overrides",
                        buildJsonArray {
                            sanitized.forEach { reminder ->
                                add(
                                    buildJsonObject {
                                        put("method", reminder.method.wire)
                                        put("minutes", reminder.minutes)
                                    }
                                )
                            }
                        }
                    )
                }
            )
        }
        if (draft.privateExtendedProperties.isNotEmpty()) {
            put(
                "extendedProperties",
                buildJsonObject {
                    put(
                        "private",
                        buildJsonObject {
                            draft.privateExtendedProperties.forEach { (k, v) -> put(k, v) }
                        }
                    )
                }
            )
        }
    }
    return payload.toString()
}

internal fun parseEventsListResponse(calendarId: String, body: String): CalendarEventsPage {
    val parsed = calJson.decodeFromString<EventsListResponse>(body)
    val events = parsed.items.mapNotNull { parseGoogleCalendarEventItem(calendarId, it) }
    return CalendarEventsPage(events = events, nextSyncToken = parsed.nextSyncToken)
}

private fun parseGoogleCalendarEventItem(calendarId: String, item: EventItem): GoogleCalendarEvent? {
    if (item.id.isBlank()) return null
    if (item.extendedProperties?.private?.get(NOTEELUS_EXT_KIND_KEY) == NOTEELUS_EXT_KIND_TASK_REMINDER) {
        return null
    }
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
    val remindFlag = when (item.extendedProperties?.private?.get(NOTEELUS_EXT_REMIND_KEY)) {
        "1" -> true
        "0" -> false
        else -> null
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
        noteelusRemindersEnabled = remindFlag,
    )
}

private fun parseTaskReminderItem(calendarId: String, item: EventItem): GoogleCalendarTaskReminderEvent? {
    if (item.id.isBlank() || item.status == "cancelled") return null
    val priv = item.extendedProperties?.private ?: return null
    if (priv[NOTEELUS_EXT_KIND_KEY] != NOTEELUS_EXT_KIND_TASK_REMINDER) return null
    val taskKey = priv[NOTEELUS_EXT_TASK_KEY]?.trim().orEmpty()
    val dateIso = item.start?.date?.takeIf { AgendaDate.parse(it) != null }
        ?: item.start?.dateTime?.let(AgendaDate::parseRfc3339EpochMillis)?.let { AgendaDate.fromEpochMillisToLocalDateTime(it).date.toIso() }
        ?: ""
    val expected = defaultGoogleCalendarReminders(allDay = true)
        .map { it.method.wire to it.minutes }
        .toSet()
    val actual = item.reminders
        ?.takeIf { it.useDefault == false }
        ?.overrides
        .orEmpty()
        .mapNotNull { ov ->
            val m = ov.method ?: return@mapNotNull null
            val min = ov.minutes ?: return@mapNotNull null
            m to min
        }
        .toSet()
    return GoogleCalendarTaskReminderEvent(
        eventId = item.id,
        calendarId = calendarId,
        taskKey = taskKey,
        title = item.summary.orEmpty(),
        dateIso = dateIso,
        hasDefaultReminders = expected.all { it in actual },
    )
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
    val extendedProperties: EventExtendedProperties? = null,
    val reminders: EventReminders? = null,
)

@Serializable
private class EventExtendedProperties(
    val private: Map<String, String>? = null,
)

@Serializable
private class EventReminders(
    val useDefault: Boolean? = null,
    val overrides: List<EventReminderOverride>? = null,
)

@Serializable
private class EventReminderOverride(
    val method: String? = null,
    val minutes: Int? = null,
)

@Serializable
private class EventDateTime(
    val date: String? = null,
    val dateTime: String? = null,
    val timeZone: String? = null,
)
