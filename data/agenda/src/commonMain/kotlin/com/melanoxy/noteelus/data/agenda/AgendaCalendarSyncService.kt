package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.database.dao.AgendaDao
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.localTimeZoneId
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

data class AgendaCalendarSyncOutcome(
    val syncedCalendars: Int = 0,
    val migratedReferences: Boolean = false,
)

private const val DIRTY_UPSERT = "UPSERT"
private const val DIRTY_DELETE = "DELETE"
private const val LOCAL_ACCOUNT_KEY = ""
private const val LOCAL_CALENDAR_ID = "local"
private const val MAX_TASK_REMINDER_TITLE_LEN = 160

private data class DesiredTaskReminder(
    val summary: String,
    val dateIso: String,
)

class AgendaCalendarSyncService(
    private val calendarAuth: CalendarAuth,
    private val driveAuth: DriveAuth,
    private val api: CalendarApiClient,
    private val agendaDao: AgendaDao,
    private val preferences: AgendaPreferences,
    private val clock: Clock = Clock.System,
    private val onLocalEventsChanged: () -> Unit = {},
    private val onLocalAgendaDataChanged: () -> Unit = {},
    private val syncLog: AgendaSyncLog? = null,
) {
    private val syncMutex = Mutex()
    private val syncStateFlow = MutableStateFlow<AgendaCalendarSyncStatus>(AgendaCalendarSyncStatus.Idle)
    val syncState: StateFlow<AgendaCalendarSyncStatus> = syncStateFlow.asStateFlow()

    private val calendarsByAccountFlow = MutableStateFlow<Map<String, List<GoogleCalendarInfo>>>(emptyMap())
    val calendarsByAccount: StateFlow<Map<String, List<GoogleCalendarInfo>>> = calendarsByAccountFlow.asStateFlow()

    suspend fun syncTaskRemindersForSpaces(spaces: List<SpaceEntity>) = syncMutex.withLock {
        val liveSpaces = spaces.filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) return@withLock
        val spacesByAccount = resolveTaskReminderSpacesByAccount(liveSpaces)
        if (spacesByAccount.isEmpty()) return@withLock
        val today = AgendaDate.today(clock)
        val remindersEnabled = preferences.googleRemindersEnabledFlow.value
        for ((emailKey, pair) in spacesByAccount) {
            val (email, accountSpaces) = pair
            try {
                var calendars = calendarsByAccountFlow.value[emailKey].orEmpty()
                if (calendars.isEmpty()) {
                    calendars = api.listCalendars(email)
                    calendarsByAccountFlow.value = calendarsByAccountFlow.value + (emailKey to calendars)
                }
                val writableCalId = calendars.firstOrNull { it.primary && it.writable }?.id
                    ?: calendars.firstOrNull { it.writable }?.id
                    ?: continue
                syncTaskRemindersForAccountUnlocked(
                    accountEmail = email,
                    calendarId = writableCalId,
                    accountSpaces = accountSpaces,
                    today = today,
                    remindersEnabled = remindersEnabled,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "agenda",
                        event = "calendar_sync_unexpected",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                }
                syncLog?.record(
                    AgendaSyncPhase.CALENDAR,
                    AgendaSyncOutcomeKind.ERROR,
                    "taskReminders($email): ${e::class.simpleName}: ${e.message.orEmpty()}",
                )
            }
        }
    }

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
        forceFullRefresh: Boolean = false,
        syncTaskReminders: Boolean = true,
    ): AgendaCalendarSyncOutcome = syncMutex.withLock {
        val liveSpaces = spaces.filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) return@withLock AgendaCalendarSyncOutcome()

        val homeSpaceId = (liveSpaces.firstOrNull { it.driveAccountEmail.isNullOrBlank() } ?: liveSpaces.minByOrNull { it.id })?.id
            ?: return@withLock AgendaCalendarSyncOutcome()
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
            return@withLock AgendaCalendarSyncOutcome()
        }

        syncStateFlow.value = AgendaCalendarSyncStatus.Syncing
        var syncedCalendars = 0
        var totalCalendars = 0
        var anyMigratedReferences = false
        var lastCalendarError: Exception? = null
        val taskReminderSpacesByAccount = resolveTaskReminderSpacesByAccount(liveSpaces)
        val today = AgendaDate.today(clock)

        try {
            for ((email, defaultSpaceId) in accountsToSync.values) {
                val calendars = api.listCalendars(email)
                calendarsByAccountFlow.value = calendarsByAccountFlow.value + (email.lowercase() to calendars)
                val primaryCal = calendars.firstOrNull { it.primary }
                if (primaryCal != null && primaryCal.id != "primary") {
                    val primaryAliasRows = agendaDao.calendarEventsForCalendar(email, "primary")
                    for (row in primaryAliasRows) {
                        agendaDao.deleteCalendarEventByKey(email, "primary", row.eventId)
                        val existingReal = agendaDao.calendarEventByKey(email, primaryCal.id, row.eventId)
                        if (existingReal == null || row.dirtyOp != null) {
                            agendaDao.upsertCalendarEvent(
                                row.copy(
                                    calendarId = primaryCal.id,
                                    colorHex = primaryCal.colorHex ?: row.colorHex,
                                )
                            )
                        }
                        if (migrateEventReferences(row.spaceId, "primary", row.eventId, primaryCal.id, row.eventId)) {
                            anyMigratedReferences = true
                        }
                    }
                }

                if (flushDirtyEvents(email)) {
                    anyMigratedReferences = true
                }

                val selectedIds = preferences.selectedCalendarIds(email)
                val visibleCalendars = if (selectedIds == null) {
                    calendars
                } else {
                    calendars.filter { it.id in selectedIds }
                }
                val visibleIds = visibleCalendars.map { it.id }.toSet()
                val cachedCalendarIds = agendaDao.calendarEventsForAccount(email).map { it.calendarId }.distinct()
                for (cachedCalId in cachedCalendarIds) {
                    if (cachedCalId !in visibleIds) {
                        agendaDao.deleteCleanCalendarEventsForCalendar(email, cachedCalId)
                        preferences.setCalendarSyncToken(email, cachedCalId, null)
                    }
                }
                if (forceFullRefresh) {
                    preferences.clearAllCalendarSyncState(email, visibleCalendars.map { it.id })
                }

                for (cal in visibleCalendars) {
                    totalCalendars += 1
                    try {
                        pullCalendar(
                            accountEmail = email,
                            calendar = cal,
                            targetSpaceId = defaultSpaceId,
                            centerDate = centerDate,
                        )
                        syncedCalendars += 1
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (offline: DriveException.Offline) {
                        throw offline
                    } catch (e: Exception) {
                        lastCalendarError = e
                        syncLog?.record(
                            AgendaSyncPhase.CALENDAR,
                            AgendaSyncOutcomeKind.ERROR,
                            "pullCalendar(${cal.id}): ${e::class.simpleName}: ${e.message.orEmpty()}",
                        )
                    }
                }

                if (syncTaskReminders) {
                    val accountSpaces = taskReminderSpacesByAccount[email.lowercase()]?.second.orEmpty()
                    val writableCalId = calendars.firstOrNull { it.primary && it.writable }?.id
                        ?: calendars.firstOrNull { it.writable }?.id
                    if (accountSpaces.isNotEmpty() && writableCalId != null) {
                        try {
                            syncTaskRemindersForAccountUnlocked(
                                accountEmail = email,
                                calendarId = writableCalId,
                                accountSpaces = accountSpaces,
                                today = today,
                                remindersEnabled = preferences.googleRemindersEnabledFlow.value,
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (e: Exception) {
                            syncLog?.record(
                                AgendaSyncPhase.CALENDAR,
                                AgendaSyncOutcomeKind.ERROR,
                                "taskReminders($email): ${e::class.simpleName}: ${e.message.orEmpty()}",
                            )
                        }
                    }
                }
            }
            if (totalCalendars > 0 && syncedCalendars == 0 && lastCalendarError != null) {
                syncStateFlow.value = AgendaCalendarSyncStatus.Error(lastCalendarError.message ?: "Calendar sync error")
            } else {
                syncStateFlow.value = AgendaCalendarSyncStatus.Synced(clock.now().toEpochMilliseconds())
                syncLog?.record(AgendaSyncPhase.CALENDAR, AgendaSyncOutcomeKind.OK, "synced=$syncedCalendars/$totalCalendars")
            }
            onLocalEventsChanged()
            if (anyMigratedReferences) onLocalAgendaDataChanged()
            AgendaCalendarSyncOutcome(
                syncedCalendars = syncedCalendars,
                migratedReferences = anyMigratedReferences,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DriveException.Offline) {
            syncStateFlow.value = AgendaCalendarSyncStatus.Offline
            syncLog?.record(AgendaSyncPhase.CALENDAR, AgendaSyncOutcomeKind.SKIP, "offline")
            AgendaCalendarSyncOutcome(syncedCalendars = syncedCalendars, migratedReferences = anyMigratedReferences)
        } catch (e: Exception) {
            syncStateFlow.value = AgendaCalendarSyncStatus.Error(e.message ?: "Calendar sync error")
            syncLog?.record(AgendaSyncPhase.CALENDAR, AgendaSyncOutcomeKind.ERROR, "${e::class.simpleName}: ${e.message.orEmpty()}")
            AgendaCalendarSyncOutcome(syncedCalendars = syncedCalendars, migratedReferences = anyMigratedReferences)
        }
    }

    private suspend fun flushDirtyEvents(accountEmail: String): Boolean {
        var migratedAny = false
        val dirty = agendaDao.dirtyCalendarEventsForAccount(accountEmail)
        for (row in dirty) {
            when (row.dirtyOp) {
                DIRTY_DELETE -> {
                    api.deleteEvent(accountEmail, row.calendarId, row.eventId)
                    agendaDao.deleteCalendarEventByKey(accountEmail, row.calendarId, row.eventId)
                }
                DIRTY_UPSERT -> {
                    val (spanStart, spanEnd) = row.inclusiveDateSpan()
                    val startParts = if (row.allDay) {
                        LocalDateTimeParts(spanStart, 0, 0)
                    } else {
                        AgendaDate.fromEpochMillisToLocalDateTime(row.startEpochMs)
                    }
                    val endParts = if (row.allDay) {
                        LocalDateTimeParts(spanEnd, 0, 0)
                    } else {
                        AgendaDate.fromEpochMillisToLocalDateTime(row.endEpochMs)
                    }
                    val isNewRemote = row.eventId.startsWith("local:")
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
                        reminders = if (isNewRemote) {
                            if (row.remindersEnabled && preferences.googleRemindersEnabledFlow.value) {
                                defaultGoogleCalendarReminders(row.allDay, startParts.hour, startParts.minute)
                            } else if (!row.remindersEnabled) {
                                emptyList()
                            } else {
                                null
                            }
                        } else {
                            null
                        },
                        privateExtendedProperties = if (isNewRemote) {
                            mapOf(NOTEELUS_EXT_REMIND_KEY to if (row.remindersEnabled) "1" else "0")
                        } else {
                            emptyMap()
                        },
                        endDateIso = endParts.date.toIso(),
                        remindersEnabled = row.remindersEnabled,
                    )
                    val created = api.upsertEvent(
                        accountEmail = accountEmail,
                        calendarId = row.calendarId,
                        existingEventId = row.eventId.takeUnless { it.startsWith("local:") },
                        draft = draft,
                    )
                    if (created.id != row.eventId) {
                        agendaDao.deleteCalendarEventByKey(accountEmail, row.calendarId, row.eventId)
                        if (migrateEventReferences(
                                spaceId = row.spaceId,
                                oldCalendarId = row.calendarId,
                                oldEventId = row.eventId,
                                newCalendarId = row.calendarId,
                                newEventId = created.id,
                            )
                        ) {
                            migratedAny = true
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
        return migratedAny
    }

    private suspend fun migrateEventReferences(
        spaceId: Long,
        oldCalendarId: String,
        oldEventId: String,
        newCalendarId: String,
        newEventId: String,
    ): Boolean {
        if (oldCalendarId == newCalendarId && oldEventId == newEventId) return false
        val now = clock.now().toEpochMilliseconds()
        var mutated = false
        val oldLinks = agendaDao.activeEventNoteLinksByEventId(spaceId, oldEventId)
        if (oldLinks.isNotEmpty()) {
            val existingNew = if (oldEventId != newEventId) {
                agendaDao.activeEventNoteLinksByEventId(spaceId, newEventId)
            } else {
                emptyList()
            }
            val updatedLinks = if (existingNew.isEmpty()) {
                oldLinks.map { it.copy(calendarId = newCalendarId, eventId = newEventId, updatedAt = now) }
            } else {
                oldLinks.map { it.copy(deletedAt = now, updatedAt = now) }
            }
            agendaDao.upsertEventNoteLinks(updatedLinks)
            mutated = true
        }
        val tasks = agendaDao.allActiveTasksForSpace(spaceId)
        val updatedTasks = mutableListOf<com.melanoxy.noteelus.core.database.entities.agenda.AgendaTaskEntity>()
        for (task in tasks) {
            var changed = false
            var nextCalId = task.linkedEventCalendarId
            var nextEvId = task.linkedEventId
            if (task.linkedEventId == oldEventId &&
                (task.linkedEventCalendarId == null ||
                    task.linkedEventCalendarId == oldCalendarId ||
                    oldCalendarId == LOCAL_CALENDAR_ID ||
                    oldCalendarId == "primary")
            ) {
                nextCalId = newCalendarId
                nextEvId = newEventId
                changed = true
            }
            val subtasks = AgendaSubtaskCodec.decodeRaw(task.subtasksJson)
            var subChanged = false
            val nextSubtasks = subtasks.map { st ->
                if (st.deletedAt == null && st.linkedEventId == oldEventId &&
                    (st.linkedEventCalendarId == null ||
                        st.linkedEventCalendarId == oldCalendarId ||
                        oldCalendarId == LOCAL_CALENDAR_ID ||
                        oldCalendarId == "primary")
                ) {
                    subChanged = true
                    st.copy(linkedEventCalendarId = newCalendarId, linkedEventId = newEventId, updatedAt = now)
                } else {
                    st
                }
            }
            if (changed || subChanged) {
                updatedTasks += task.copy(
                    linkedEventCalendarId = nextCalId,
                    linkedEventId = nextEvId,
                    subtasksJson = if (subChanged) AgendaSubtaskCodec.encode(nextSubtasks) else task.subtasksJson,
                    updatedAt = now,
                )
            }
        }
        if (updatedTasks.isNotEmpty()) {
            agendaDao.upsertTasks(updatedTasks)
            mutated = true
        }
        return mutated
    }

    private suspend fun pullCalendar(
        accountEmail: String,
        calendar: GoogleCalendarInfo,
        targetSpaceId: Long,
        centerDate: AgendaDate,
    ): List<GoogleCalendarEvent> {
        val fetchMinDate = centerDate.minusDays(90)
        val fetchMaxDate = centerDate.plusDays(180)
        val fetchMinDay = fetchMinDate.toEpochDay()
        val fetchMaxDay = fetchMaxDate.toEpochDay()
        val fetchMinMs = fetchMinDate.toLocalEpochMillis(0, 0)
        val fetchMaxMs = fetchMaxDate.toLocalEpochMillis(23, 59)
        val requiredMinDay = centerDate.minusDays(14).toEpochDay()
        val requiredMaxDay = centerDate.plusDays(28).toEpochDay()

        val token = preferences.calendarSyncToken(accountEmail, calendar.id)
        val syncedWindow = preferences.calendarSyncedWindow(accountEmail, calendar.id)

        if (token == null || syncedWindow == null) {
            preferences.setCalendarSyncToken(accountEmail, calendar.id, null)
            val fullPage = api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = fetchMinMs,
                timeMaxMs = fetchMaxMs,
                syncToken = null,
            )
            upsertPulledEvents(accountEmail, calendar, targetSpaceId, fullPage.events)
            fullPage.nextSyncToken?.let { preferences.setCalendarSyncToken(accountEmail, calendar.id, it) }
            preferences.setCalendarSyncedWindow(accountEmail, calendar.id, fetchMinDay, fetchMaxDay)
            return fullPage.events
        }

        val collected = mutableListOf<GoogleCalendarEvent>()
        var windowMin = syncedWindow.first
        var windowMax = syncedWindow.second

        if (requiredMinDay < windowMin) {
            val backMaxMs = AgendaDate.fromEpochDay(windowMin).toLocalEpochMillis(23, 59)
            val backPage = api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = fetchMinMs,
                timeMaxMs = backMaxMs,
                syncToken = null,
            )
            upsertPulledEvents(accountEmail, calendar, targetSpaceId, backPage.events)
            collected += backPage.events
            windowMin = minOf(windowMin, fetchMinDay)
        }
        if (requiredMaxDay > windowMax) {
            val fwdMinMs = AgendaDate.fromEpochDay(windowMax).toLocalEpochMillis(0, 0)
            val fwdPage = api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = fwdMinMs,
                timeMaxMs = fetchMaxMs,
                syncToken = null,
            )
            upsertPulledEvents(accountEmail, calendar, targetSpaceId, fwdPage.events)
            collected += fwdPage.events
            windowMax = maxOf(windowMax, fetchMaxDay)
        }
        if (windowMin != syncedWindow.first || windowMax != syncedWindow.second) {
            preferences.setCalendarSyncedWindow(accountEmail, calendar.id, windowMin, windowMax)
        }

        val incrementalPage = try {
            api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = fetchMinMs,
                timeMaxMs = fetchMaxMs,
                syncToken = token,
            )
        } catch (e: Exception) {
            val resetNeeded = e is SyncTokenExpiredException || (e is DriveException.Http && e.status == 400)
            if (!resetNeeded) throw e
            preferences.setCalendarSyncToken(accountEmail, calendar.id, null)
            val resetPage = api.listEvents(
                accountEmail = accountEmail,
                calendarId = calendar.id,
                timeMinMs = fetchMinMs,
                timeMaxMs = fetchMaxMs,
                syncToken = null,
            )
            upsertPulledEvents(accountEmail, calendar, targetSpaceId, resetPage.events)
            resetPage.nextSyncToken?.let { preferences.setCalendarSyncToken(accountEmail, calendar.id, it) }
            preferences.setCalendarSyncedWindow(accountEmail, calendar.id, fetchMinDay, fetchMaxDay)
            return collected + resetPage.events
        }

        upsertPulledEvents(accountEmail, calendar, targetSpaceId, incrementalPage.events)
        incrementalPage.nextSyncToken?.let { preferences.setCalendarSyncToken(accountEmail, calendar.id, it) }
        collected += incrementalPage.events
        return collected
    }

    private suspend fun upsertPulledEvents(
        accountEmail: String,
        calendar: GoogleCalendarInfo,
        targetSpaceId: Long,
        events: List<GoogleCalendarEvent>,
    ) {
        val now = clock.now().toEpochMilliseconds()
        val upserts = mutableListOf<AgendaCalendarEventCacheEntity>()
        for (ev in events) {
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
                    remindersEnabled = ev.noteelusRemindersEnabled ?: existing?.remindersEnabled ?: false,
                )
            }
        }
        if (upserts.isNotEmpty()) {
            agendaDao.upsertCalendarEvents(upserts)
        }
    }

    suspend fun createOrUpdateEvent(
        space: SpaceEntity,
        existingEvent: AgendaCalendarEventCacheEntity?,
        draft: GoogleCalendarEventDraft,
        calendarIdOverride: String? = null,
        accountEmailOverride: String? = null,
    ): SavedCalendarEventRef {
        val date = AgendaDate.parse(draft.dateIso) ?: AgendaDate.today(clock)
        val endDate = draft.resolvedEndDate(date)
        val startMs: Long
        val endMs: Long
        if (draft.allDay) {
            startMs = date.toEpochDay() * 86_400_000L
            endMs = endDate.plusDays(1).toEpochDay() * 86_400_000L
        } else {
            startMs = date.toLocalEpochMillis(draft.startHour, draft.startMinute)
            val candidateEnd = endDate.toLocalEpochMillis(draft.endHour, draft.endMinute)
            endMs = if (candidateEnd > startMs) candidateEnd else startMs + 3_600_000L
        }

        val email = accountEmailOverride?.takeIf { it.isNotEmpty() }
            ?: existingEvent?.accountEmail?.takeIf { it.isNotEmpty() }
            ?: accountEmailForSpace(space)?.takeIf { calendarAuth.stateFor(it) is CalendarAccountState.Connected }
            ?: calendarAuth.accounts.value.values.filterIsInstance<CalendarAccountState.Connected>().firstOrNull()?.email
        val isCalendarConnected = email != null && calendarAuth.stateFor(email) is CalendarAccountState.Connected
        val now = clock.now().toEpochMilliseconds()
        val tzId = localTimeZoneId()

        val isNewRemoteEvent = existingEvent == null || existingEvent.eventId.startsWith("local:")
        val effectiveRemindersEnabled = draft.remindersEnabled
            ?: draft.reminders?.isNotEmpty()
            ?: existingEvent?.remindersEnabled
            ?: (isNewRemoteEvent && preferences.googleRemindersEnabledFlow.value)

        if (email == null || !isCalendarConnected) {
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
                    remindersEnabled = effectiveRemindersEnabled,
                )
            )
            onLocalEventsChanged()
            return SavedCalendarEventRef(calendarId = calId, eventId = eventId)
        }

        var calendars = calendarsByAccountFlow.value[email.lowercase()].orEmpty()
        if (calendars.isEmpty()) {
            calendars = refreshCalendarsForAccount(email)
        }
        val oldKey = existingEvent?.let { Triple(it.accountEmail, it.calendarId, it.eventId) }
        val chosenCalId = calendarIdOverride
            ?: existingEvent?.calendarId?.takeUnless { it == LOCAL_CALENDAR_ID || (it == "primary" && calendars.any { cal -> cal.primary }) }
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
            remindersEnabled = effectiveRemindersEnabled,
        )
        if (oldKey != null && oldKey != Triple(email, chosenCalId, provisionalId)) {
            agendaDao.deleteCalendarEventByKey(oldKey.first, oldKey.second, oldKey.third)
        }
        agendaDao.upsertCalendarEvent(optimistic)

        val remindersExplicitlyChangedOnEdit = !isNewRemoteEvent && (
            draft.reminders != null ||
                (draft.remindersEnabled != null && draft.remindersEnabled != existingEvent.remindersEnabled)
            )
        val effectiveReminders = when {
            draft.reminders != null -> draft.reminders
            isNewRemoteEvent -> if (effectiveRemindersEnabled && preferences.googleRemindersEnabledFlow.value) {
                defaultGoogleCalendarReminders(
                    allDay = draft.allDay,
                    startHour = draft.startHour,
                    startMinute = draft.startMinute,
                )
            } else if (draft.remindersEnabled == false) {
                emptyList()
            } else {
                null
            }
            remindersExplicitlyChangedOnEdit -> if (effectiveRemindersEnabled && preferences.googleRemindersEnabledFlow.value) {
                defaultGoogleCalendarReminders(
                    allDay = draft.allDay,
                    startHour = draft.startHour,
                    startMinute = draft.startMinute,
                )
            } else if (!effectiveRemindersEnabled) {
                emptyList()
            } else {
                null
            }
            else -> null
        }
        val effectiveExtProps = if (isNewRemoteEvent || remindersExplicitlyChangedOnEdit) {
            draft.privateExtendedProperties + (NOTEELUS_EXT_REMIND_KEY to if (effectiveRemindersEnabled) "1" else "0")
        } else {
            draft.privateExtendedProperties
        }
        val effectiveDraft = draft.copy(
            reminders = effectiveReminders,
            privateExtendedProperties = effectiveExtProps,
            remindersEnabled = effectiveRemindersEnabled,
        )

        return try {
            val remote = api.upsertEvent(
                accountEmail = email,
                calendarId = chosenCalId,
                existingEventId = existingEvent?.eventId?.takeUnless { it.startsWith("local:") },
                draft = effectiveDraft,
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
            var migratedRefs = false
            if (oldKey != null) {
                if (migrateEventReferences(
                        spaceId = existingEvent.spaceId,
                        oldCalendarId = oldKey.second,
                        oldEventId = oldKey.third,
                        newCalendarId = chosenCalId,
                        newEventId = remote.id,
                    )
                ) {
                    migratedRefs = true
                }
            } else if (provisionalId != remote.id) {
                if (migrateEventReferences(
                        spaceId = space.id,
                        oldCalendarId = chosenCalId,
                        oldEventId = provisionalId,
                        newCalendarId = chosenCalId,
                        newEventId = remote.id,
                    )
                ) {
                    migratedRefs = true
                }
            }
            var finalEventId = remote.id
            if (draft.recurrence != AgendaEventRecurrence.None) {
                val targetCal = chosenCal ?: GoogleCalendarInfo(
                    id = chosenCalId,
                    summary = chosenCalId,
                    colorHex = colorHex,
                    writable = true,
                )
                preferences.setCalendarSyncToken(email, chosenCalId, null)
                val pulled = runCatching {
                    pullCalendar(
                        accountEmail = email,
                        calendar = targetCal,
                        targetSpaceId = existingEvent?.spaceId ?: space.id,
                        centerDate = date,
                    )
                }.getOrDefault(emptyList())
                val expandedInstances = pulled.filter { !it.cancelled && it.id.startsWith("${remote.id}_") }
                if (expandedInstances.isNotEmpty()) {
                    agendaDao.deleteCalendarEventByKey(email, chosenCalId, remote.id)
                    val preferredInstance = expandedInstances.minByOrNull { kotlin.math.abs(it.startEpochMs - startMs) }
                        ?: expandedInstances.first()
                    finalEventId = preferredInstance.id
                    if (migrateEventReferences(
                            spaceId = existingEvent?.spaceId ?: space.id,
                            oldCalendarId = chosenCalId,
                            oldEventId = remote.id,
                            newCalendarId = chosenCalId,
                            newEventId = finalEventId,
                        )
                    ) {
                        migratedRefs = true
                    }
                }
            }
            onLocalEventsChanged()
            if (migratedRefs) onLocalAgendaDataChanged()
            SavedCalendarEventRef(calendarId = chosenCalId, eventId = finalEventId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            syncLog?.record(AgendaSyncPhase.CALENDAR, AgendaSyncOutcomeKind.ERROR, "upsertEvent($chosenCalId): ${e::class.simpleName}: ${e.message.orEmpty()}")
            // Kept with dirtyOp=UPSERT in cache for next sync
            onLocalEventsChanged()
            SavedCalendarEventRef(calendarId = chosenCalId, eventId = provisionalId)
        }
    }

    suspend fun deleteEvent(event: AgendaCalendarEventCacheEntity) {
        if (event.accountEmail.isEmpty() || event.eventId.startsWith("local:")) {
            agendaDao.deleteCalendarEventByKey(event.accountEmail, event.calendarId, event.eventId)
            onLocalEventsChanged()
            return
        }
        if (calendarAuth.stateFor(event.accountEmail) !is CalendarAccountState.Connected) {
            agendaDao.deleteCalendarEventByKey(event.accountEmail, event.calendarId, event.eventId)
            onLocalEventsChanged()
            return
        }
        agendaDao.upsertCalendarEvent(event.copy(dirtyOp = DIRTY_DELETE, updatedAt = clock.now().toEpochMilliseconds()))
        try {
            api.deleteEvent(event.accountEmail, event.calendarId, event.eventId)
            agendaDao.deleteCalendarEventByKey(event.accountEmail, event.calendarId, event.eventId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            syncLog?.record(AgendaSyncPhase.CALENDAR, AgendaSyncOutcomeKind.ERROR, "deleteEvent(${event.eventId}): ${e::class.simpleName}: ${e.message.orEmpty()}")
            // Kept as DIRTY_DELETE to flush later
        } finally {
            onLocalEventsChanged()
        }
    }

    private fun resolveTaskReminderSpacesByAccount(
        liveSpaces: List<SpaceEntity>,
    ): LinkedHashMap<String, Pair<String, MutableList<SpaceEntity>>> {
        val homeSpace = liveSpaces.firstOrNull { it.driveAccountEmail.isNullOrBlank() }
            ?: liveSpaces.minByOrNull { it.id }
            ?: return linkedMapOf()
        val result = linkedMapOf<String, Pair<String, MutableList<SpaceEntity>>>()
        for (space in liveSpaces) {
            val email = accountEmailForSpace(space) ?: continue
            if (calendarAuth.stateFor(email) !is CalendarAccountState.Connected) continue
            val key = email.lowercase()
            val entry = result.getOrPut(key) { email to mutableListOf() }
            entry.second.add(space)
        }
        if (result.isEmpty()) {
            val standalone = calendarAuth.accounts.value.values
                .filterIsInstance<CalendarAccountState.Connected>()
                .firstOrNull()
            if (standalone != null) {
                result[standalone.email.lowercase()] = standalone.email to mutableListOf(homeSpace)
            }
        }
        return result
    }

    private suspend fun syncTaskRemindersForAccountUnlocked(
        accountEmail: String,
        calendarId: String,
        accountSpaces: List<SpaceEntity>,
        today: AgendaDate,
        remindersEnabled: Boolean = preferences.googleRemindersEnabledFlow.value,
    ) {
        val desired = linkedMapOf<String, DesiredTaskReminder>()
        if (remindersEnabled) {
            val activeTasks = accountSpaces.flatMap { space ->
                agendaDao.allActiveTasksForSpace(space.id).filter { task ->
                    task.deletedAt == null && !task.done && task.boardStatus != AgendaBoardStatus.DONE.wire
                }
            }

            // Scheduled subtasks with reminders explicitly enabled
            for (task in activeTasks) {
                val taskTitle = task.title.trim()
                val subtasks = AgendaSubtaskCodec.decode(task.subtasksJson)
                for (sub in subtasks) {
                    if (sub.done || !sub.remindersEnabled) continue
                    val subDate = AgendaDate.parse(sub.dueDateIso) ?: continue
                    if (subDate < today) continue
                    val subTitle = sub.title.trim()
                    if (subTitle.isEmpty()) continue
                    val summary = if (taskTitle.isNotEmpty()) {
                        "☑ $subTitle ($taskTitle)"
                    } else {
                        "☑ $subTitle"
                    }
                    desired["sub:${task.uuid}:${sub.id}"] = DesiredTaskReminder(
                        summary = summary.take(MAX_TASK_REMINDER_TITLE_LEN),
                        dateIso = subDate.toIso(),
                    )
                }
            }

            // Top-level scheduled tasks with reminders explicitly enabled
            for (task in activeTasks) {
                if (!task.remindersEnabled) continue
                val taskTitle = task.title.trim()
                if (taskTitle.isEmpty()) continue
                val taskDateIso = task.dueDateIso?.takeIf { it.isNotBlank() }
                    ?: task.dateIso?.takeIf { it.isNotBlank() }
                val taskDate = AgendaDate.parse(taskDateIso) ?: continue
                if (taskDate < today) continue
                desired["task:${task.uuid}"] = DesiredTaskReminder(
                    summary = "☑ $taskTitle".take(MAX_TASK_REMINDER_TITLE_LEN),
                    dateIso = taskDate.toIso(),
                )
            }
        }

        val remoteItems = api.listTaskReminderEvents(accountEmail, calendarId)
        if (desired.isEmpty() && remoteItems.isEmpty()) return

        val remoteByKey = linkedMapOf<String, GoogleCalendarTaskReminderEvent>()
        val deleteIds = linkedSetOf<String>()
        for (remote in remoteItems) {
            if (remote.taskKey in desired && remote.eventId == deterministicTaskReminderEventId(remote.taskKey)) {
                remoteByKey[remote.taskKey] = remote
            } else {
                deleteIds += remote.eventId
            }
        }

        val defaultOverrides = defaultGoogleCalendarReminders(allDay = true)
        for ((taskKey, want) in desired) {
            val existing = remoteByKey[taskKey]
            val needsUpsert = existing == null ||
                existing.title != want.summary ||
                existing.dateIso != want.dateIso ||
                !existing.hasDefaultReminders
            if (needsUpsert) {
                api.upsertEvent(
                    accountEmail = accountEmail,
                    calendarId = calendarId,
                    existingEventId = existing?.eventId,
                    draft = GoogleCalendarEventDraft(
                        title = want.summary,
                        dateIso = want.dateIso,
                        allDay = true,
                        reminders = defaultOverrides,
                        transparent = true,
                        privateExtendedProperties = mapOf(
                            NOTEELUS_EXT_KIND_KEY to NOTEELUS_EXT_KIND_TASK_REMINDER,
                            NOTEELUS_EXT_TASK_KEY to taskKey,
                        ),
                        deterministicEventId = deterministicTaskReminderEventId(taskKey),
                    ),
                )
            }
        }

        for (eventId in deleteIds) {
            try {
                api.deleteEvent(accountEmail, calendarId, eventId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "agenda",
                        event = "calendar_sync_unexpected",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                }
                syncLog?.record(AgendaSyncPhase.CALENDAR, AgendaSyncOutcomeKind.ERROR, "deleteReminder($eventId): ${e::class.simpleName}: ${e.message.orEmpty()}")
            }
        }
    }

    suspend fun disconnectAndClearAccount(email: String) {
        val knownCalIds = buildSet {
            add("primary")
            agendaDao.calendarEventsForAccount(email).forEach { add(it.calendarId) }
            calendarsByAccountFlow.value[email.lowercase()].orEmpty().forEach { add(it.id) }
        }
        preferences.clearAllCalendarSyncState(email, knownCalIds)
        calendarAuth.disconnect(email)
        agendaDao.deleteAllCalendarEventsForAccount(email)
        calendarsByAccountFlow.value = calendarsByAccountFlow.value - email.lowercase()
    }
}
