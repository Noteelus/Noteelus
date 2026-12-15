package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.local.dao.AgendaDao
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.services.localTimeZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.uuid.Uuid

sealed interface AgendaCalendarSyncStatus {
    data object Idle : AgendaCalendarSyncStatus
    data object Syncing : AgendaCalendarSyncStatus
    data class Synced(val atEpochMs: Long) : AgendaCalendarSyncStatus
    data object Offline : AgendaCalendarSyncStatus
    data class Error(val message: String) : AgendaCalendarSyncStatus
}

data class SavedCalendarEventRef(
    val calendarId: String,
    val eventId: String,
)

private const val DIRTY_UPSERT = "UPSERT"
private const val DIRTY_DELETE = "DELETE"
private const val LOCAL_ACCOUNT_KEY = ""
private const val LOCAL_CALENDAR_ID = "local"

class AgendaCalendarSyncService(
    private val calendarAuth: CalendarAuth,
    private val driveAuth: DriveAuth,
    private val api: CalendarApiClient,
    private val agendaDao: AgendaDao,
    private val preferences: AgendaPreferences,
    private val clock: Clock = Clock.System,
) {
    private val syncMutex = Mutex()
    private val syncStateFlow = MutableStateFlow<AgendaCalendarSyncStatus>(AgendaCalendarSyncStatus.Idle)
    val syncState: StateFlow<AgendaCalendarSyncStatus> = syncStateFlow.asStateFlow()

    private val calendarsByAccountFlow = MutableStateFlow<Map<String, List<GoogleCalendarInfo>>>(emptyMap())
    val calendarsByAccount: StateFlow<Map<String, List<GoogleCalendarInfo>>> = calendarsByAccountFlow.asStateFlow()

    fun primaryDriveEmail(): String? = when (val acc = driveAuth.account.value) {
        is DriveAccount.SignedIn -> acc.email
        is DriveAccount.MustReconnect -> acc.email
        else -> null
    }

    fun accountEmailForSpace(space: SpaceEntity): String? {
        val explicit = space.driveAccountEmail?.takeIf { it.isNotBlank() }
        return explicit ?: primaryDriveEmail()
    }

    suspend fun refreshCalendarsForAccount(accountEmail: String): List<GoogleCalendarInfo> {
        if (calendarAuth.stateFor(accountEmail) !is CalendarAccountState.Connected) return emptyList()
        return try {
            val list = api.listCalendars(accountEmail)
            calendarsByAccountFlow.value = calendarsByAccountFlow.value + (accountEmail.lowercase() to list)
            list
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            calendarsByAccountFlow.value[accountEmail.lowercase()].orEmpty()
        }
    }

    suspend fun syncForSpaces(
        spaces: List<SpaceEntity>,
        centerDate: AgendaDate = AgendaDate.today(clock),
    ) = syncMutex.withLock {
        val liveSpaces = spaces.filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) return@withLock

        val homeSpaceId = (liveSpaces.firstOrNull { it.driveAccountEmail.isNullOrBlank() } ?: liveSpaces.minByOrNull { it.id })?.id
            ?: return@withLock
        val accountsToSync = linkedMapOf<String, Pair<String, Long>>()
        for (space in liveSpaces) {
            val email = accountEmailForSpace(space) ?: continue
            if (calendarAuth.stateFor(email) !is CalendarAccountState.Connected) continue
            accountsToSync.getOrPut(email.lowercase()) { email to space.id }
        }
        for (state in calendarAuth.accounts.value.values) {
            if (state is CalendarAccountState.Connected) {
                accountsToSync.getOrPut(state.email.lowercase()) { state.email to homeSpaceId }
            }
        }
        if (accountsToSync.isEmpty()) {
            syncStateFlow.value = AgendaCalendarSyncStatus.Idle
            return@withLock
        }

        syncStateFlow.value = AgendaCalendarSyncStatus.Syncing
        val timeMinMs = centerDate.minusDays(28).toLocalEpochMillis(0, 0)
        val timeMaxMs = centerDate.plusDays(84).toLocalEpochMillis(23, 59)

        try {
            for ((email, defaultSpaceId) in accountsToSync.values) {
                flushDirtyEvents(email)
                val calendars = api.listCalendars(email)
                calendarsByAccountFlow.value = calendarsByAccountFlow.value + (email.lowercase() to calendars)
                val selectedIds = preferences.selectedCalendarIds(email)
                val visibleCalendars = if (selectedIds == null) {
                    calendars
                } else {
                    calendars.filter { it.id in selectedIds }
                }

                for (cal in visibleCalendars) {
                    pullCalendar(
                        accountEmail = email,
                        calendar = cal,
                        targetSpaceId = defaultSpaceId,
                        timeMinMs = timeMinMs,
                        timeMaxMs = timeMaxMs,
                    )
                }
            }
            syncStateFlow.value = AgendaCalendarSyncStatus.Synced(clock.now().toEpochMilliseconds())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DriveException.Offline) {
            syncStateFlow.value = AgendaCalendarSyncStatus.Offline
        } catch (e: Exception) {
            syncStateFlow.value = AgendaCalendarSyncStatus.Error(e.message ?: "Calendar sync error")
        }
    }

    private suspend fun flushDirtyEvents(accountEmail: String) {
        val dirty = agendaDao.dirtyCalendarEventsForAccount(accountEmail)
        for (row in dirty) {
            when (row.dirtyOp) {
                DIRTY_DELETE -> {
                    api.deleteEvent(accountEmail, row.calendarId, row.eventId)
                    agendaDao.deleteCalendarEventByKey(accountEmail, row.calendarId, row.eventId)
                }
                DIRTY_UPSERT -> {
                    val startParts = AgendaDate.fromEpochMillisToLocalDateTime(row.startEpochMs)
                    val endParts = AgendaDate.fromEpochMillisToLocalDateTime(row.endEpochMs)
                    val draft = GoogleCalendarEventDraft(
                        title = row.title,
                        dateIso = startParts.date.toIso(),
                        startHour = startParts.hour,
                        startMinute = startParts.minute,
                        endHour = endParts.hour,
                        endMinute = endParts.minute,
                        allDay = row.allDay,
                        location = row.location,
                        recurrence = AgendaEventRecurrence.fromRrule(row.recurrenceRule),
                    )
                    val created = api.upsertEvent(
                        accountEmail = accountEmail,
                        calendarId = row.calendarId,
                        existingEventId = row.eventId.takeUnless { it.startsWith("local:") },
                        draft = draft,
                    )
                    if (created.id != row.eventId) {
                        agendaDao.deleteCalendarEventByKey(accountEmail, row.calendarId, row.eventId)
                        val links = agendaDao.activeEventNoteLinksByEventId(row.spaceId, row.eventId)
                        if (links.isNotEmpty()) {
                            val now = clock.now().toEpochMilliseconds()
                            agendaDao.upsertEventNoteLinks(
                                links.map { it.copy(calendarId = row.calendarId, eventId = created.id, updatedAt = now) }
                            )
                        }
                    }
                    agendaDao.upsertCalendarEvent(
                        row.copy(
                            eventId = created.id,
                            etag = created.etag,
                            dirtyOp = null,
                            updatedAt = clock.now().toEpochMilliseconds(),
                        )
                    )
                }
            }
        }
    }

    private suspend fun pullCalendar(
        accountEmail: String,
        calendar: GoogleCalendarInfo,
        targetSpaceId: Long,
        timeMinMs: Long,
        timeMaxMs: Long,
    ) {
        var token = preferences.calendarSyncToken(accountEmail, calendar.id)
        val page = try {
            api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = timeMinMs,
                timeMaxMs = timeMaxMs,
                syncToken = token,
            )
        } catch (_: SyncTokenExpiredException) {
            preferences.setCalendarSyncToken(accountEmail, calendar.id, null)
            token = null
            api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = timeMinMs,
                timeMaxMs = timeMaxMs,
                syncToken = null,
            )
        }

        val now = clock.now().toEpochMilliseconds()
        val upserts = mutableListOf<AgendaCalendarEventCacheEntity>()
        for (ev in page.events) {
            if (ev.cancelled) {
                agendaDao.deleteCalendarEventByKey(accountEmail, calendar.id, ev.id)
            } else {
                val existing = agendaDao.calendarEventByKey(accountEmail, calendar.id, ev.id)
                if (existing?.dirtyOp != null) continue
                upserts += AgendaCalendarEventCacheEntity(
                    accountEmail = accountEmail,
                    calendarId = calendar.id,
                    eventId = ev.id,
                    spaceId = existing?.spaceId ?: targetSpaceId,
                    title = ev.title,
                    startEpochMs = ev.startEpochMs,
                    endEpochMs = ev.endEpochMs,
                    allDay = ev.allDay,
                    timeZone = ev.timeZone,
                    colorHex = calendar.colorHex,
                    location = ev.location,
                    etag = ev.etag,
                    dirtyOp = null,
                    updatedAt = now,
                    recurrenceRule = ev.recurrenceRule ?: existing?.recurrenceRule,
                )
            }
        }
        if (upserts.isNotEmpty()) {
            agendaDao.upsertCalendarEvents(upserts)
        }
        page.nextSyncToken?.let { preferences.setCalendarSyncToken(accountEmail, calendar.id, it) }
    }

    suspend fun createOrUpdateEvent(
        space: SpaceEntity,
        existingEvent: AgendaCalendarEventCacheEntity?,
        draft: GoogleCalendarEventDraft,
        calendarIdOverride: String? = null,
        accountEmailOverride: String? = null,
    ): SavedCalendarEventRef {
        val date = AgendaDate.parse(draft.dateIso) ?: AgendaDate.today(clock)
        val startMs: Long
        val endMs: Long
        if (draft.allDay) {
            startMs = date.toEpochDay() * 86_400_000L
            endMs = date.plusDays(1).toEpochDay() * 86_400_000L
        } else {
            startMs = date.toLocalEpochMillis(draft.startHour, draft.startMinute)
            val candidateEnd = date.toLocalEpochMillis(draft.endHour, draft.endMinute)
            endMs = if (candidateEnd > startMs) candidateEnd else startMs + 3_600_000L
        }

        val email = accountEmailOverride?.takeIf { it.isNotEmpty() }
            ?: existingEvent?.accountEmail?.takeIf { it.isNotEmpty() }
            ?: accountEmailForSpace(space)?.takeIf { calendarAuth.stateFor(it) is CalendarAccountState.Connected }
            ?: calendarAuth.accounts.value.values.filterIsInstance<CalendarAccountState.Connected>().firstOrNull()?.email
        val isCalendarConnected = email != null && calendarAuth.stateFor(email) is CalendarAccountState.Connected
        val now = clock.now().toEpochMilliseconds()
        val tzId = localTimeZoneId()

        if (!isCalendarConnected || email == null) {
            val eventId = existingEvent?.eventId ?: "local:${Uuid.random()}"
            val calId = existingEvent?.calendarId ?: LOCAL_CALENDAR_ID
            agendaDao.upsertCalendarEvent(
                AgendaCalendarEventCacheEntity(
                    accountEmail = LOCAL_ACCOUNT_KEY,
                    calendarId = calId,
                    eventId = eventId,
                    spaceId = space.id,
                    title = draft.title.trim(),
                    startEpochMs = startMs,
                    endEpochMs = endMs,
                    allDay = draft.allDay,
                    timeZone = tzId,
                    colorHex = existingEvent?.colorHex,
                    location = draft.location?.trim()?.takeIf { it.isNotEmpty() },
                    etag = null,
                    dirtyOp = null,
                    updatedAt = now,
                    recurrenceRule = draft.recurrence.rrule,
                )
            )
            return SavedCalendarEventRef(calendarId = calId, eventId = eventId)
        }

        val calendars = calendarsByAccountFlow.value[email.lowercase()].orEmpty()
        val chosenCalId = calendarIdOverride
            ?: existingEvent?.calendarId?.takeUnless { it == LOCAL_CALENDAR_ID }
            ?: calendars.firstOrNull { it.primary && it.writable }?.id
            ?: calendars.firstOrNull { it.writable }?.id
            ?: "primary"
        val chosenCal = calendars.firstOrNull { it.id == chosenCalId }
        val colorHex = chosenCal?.colorHex ?: existingEvent?.colorHex

        val provisionalId = existingEvent?.eventId ?: "local:${Uuid.random()}"
        val optimistic = AgendaCalendarEventCacheEntity(
            accountEmail = email,
            calendarId = chosenCalId,
            eventId = provisionalId,
            spaceId = space.id,
            title = draft.title.trim(),
            startEpochMs = startMs,
            endEpochMs = endMs,
            allDay = draft.allDay,
            timeZone = tzId,
            colorHex = colorHex,
            location = draft.location?.trim()?.takeIf { it.isNotEmpty() },
            etag = existingEvent?.etag,
            dirtyOp = DIRTY_UPSERT,
            updatedAt = now,
            recurrenceRule = draft.recurrence.rrule,
        )
        agendaDao.upsertCalendarEvent(optimistic)

        return try {
            val remote = api.upsertEvent(
                accountEmail = email,
                calendarId = chosenCalId,
                existingEventId = existingEvent?.eventId?.takeUnless { it.startsWith("local:") },
                draft = draft,
            )
            if (remote.id != provisionalId) {
                agendaDao.deleteCalendarEventByKey(email, chosenCalId, provisionalId)
            }
            agendaDao.upsertCalendarEvent(
                optimistic.copy(
                    eventId = remote.id,
                    etag = remote.etag,
                    dirtyOp = null,
                    updatedAt = clock.now().toEpochMilliseconds(),
                    recurrenceRule = remote.recurrenceRule ?: draft.recurrence.rrule,
                )
            )
            if (draft.recurrence != AgendaEventRecurrence.None) {
                val targetCal = chosenCal ?: GoogleCalendarInfo(
                    id = chosenCalId,
                    summary = chosenCalId,
                    colorHex = colorHex,
                    writable = true,
                )
                preferences.setCalendarSyncToken(email, chosenCalId, null)
                runCatching {
                    pullCalendar(
                        accountEmail = email,
                        calendar = targetCal,
                        targetSpaceId = existingEvent?.spaceId ?: space.id,
                        timeMinMs = date.minusDays(28).toLocalEpochMillis(0, 0),
                        timeMaxMs = date.plusDays(84).toLocalEpochMillis(23, 59),
                    )
                }
            }
            SavedCalendarEventRef(calendarId = chosenCalId, eventId = remote.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Kept with dirtyOp=UPSERT in cache for next sync
            SavedCalendarEventRef(calendarId = chosenCalId, eventId = provisionalId)
        }
    }

    suspend fun deleteEvent(event: AgendaCalendarEventCacheEntity) {
        if (event.accountEmail.isEmpty() || event.eventId.startsWith("local:")) {
            agendaDao.deleteCalendarEventByKey(event.accountEmail, event.calendarId, event.eventId)
            return
        }
        if (calendarAuth.stateFor(event.accountEmail) !is CalendarAccountState.Connected) {
            agendaDao.deleteCalendarEventByKey(event.accountEmail, event.calendarId, event.eventId)
            return
        }
        agendaDao.upsertCalendarEvent(event.copy(dirtyOp = DIRTY_DELETE, updatedAt = clock.now().toEpochMilliseconds()))
        try {
            api.deleteEvent(event.accountEmail, event.calendarId, event.eventId)
            agendaDao.deleteCalendarEventByKey(event.accountEmail, event.calendarId, event.eventId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Kept as DIRTY_DELETE to flush later
        }
    }

    suspend fun disconnectAndClearAccount(email: String) {
        calendarAuth.disconnect(email)
        agendaDao.deleteAllCalendarEventsForAccount(email)
        calendarsByAccountFlow.value = calendarsByAccountFlow.value - email.lowercase()
    }
}
