package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class AgendaCalendarSyncTest {

    private lateinit var db: NoteeDatabase
    private lateinit var prefs: AgendaPreferences
    private lateinit var fakeApi: FakeCalendarApi
    private lateinit var syncService: AgendaCalendarSyncService
    private lateinit var calAuth: FakeCalendarAuth
    private var offline = false
    private var nowMs = 1_765_360_000_000L // 2025/2026 test baseline

    private class FakeCalendarAuth : CalendarAuth {
        private val map = MutableStateFlow<Map<String, CalendarAccountState>>(
            mapOf("perso@example.com" to CalendarAccountState.Connected("perso@example.com"))
        )
        override val accounts: StateFlow<Map<String, CalendarAccountState>> = map.asStateFlow()
        fun addConnectedAccount(email: String) {
            map.value = map.value + (email.lowercase() to CalendarAccountState.Connected(email))
        }
        override suspend fun connect(email: String): Boolean = true
        override suspend fun disconnect(email: String) {
            map.value = map.value - email.lowercase()
        }
        override suspend fun accessToken(email: String, forceRefresh: Boolean): String? = "token"
    }

    private class FakeDriveAuth : DriveAuth {
        override val account = MutableStateFlow<DriveAccount>(DriveAccount.SignedIn("perso@example.com"))
        override suspend fun accessToken(forceRefresh: Boolean): String = "drive-token"
        override suspend fun signIn() {}
        override suspend fun signOut() {}
    }

    private inner class FakeCalendarApi : CalendarApiClient {
        val remoteEvents = linkedMapOf<String, GoogleCalendarEvent>()
        val taskReminderEvents = linkedMapOf<String, GoogleCalendarTaskReminderEvent>()
        val syncedAccounts = mutableListOf<String>()
        val lastDraftById = linkedMapOf<String, GoogleCalendarEventDraft>()
        val deletedIds = mutableListOf<String>()
        var nextId = 1
        var nextReminderId = 1
        var calendarsOverride: ((String) -> List<GoogleCalendarInfo>)? = null
        var expandRecurringOnPull = false
        var filterByTimeWindowWhenNoSyncToken = false
        var listCalls: MutableList<Pair<String, String?>> = mutableListOf()
        var calendarFailureOverride: ((calendarId: String, syncToken: String?) -> Exception?)? = null

        override suspend fun listCalendars(accountEmail: String): List<GoogleCalendarInfo> {
            if (offline) throw DriveException.Offline()
            return calendarsOverride?.invoke(accountEmail)
                ?: listOf(GoogleCalendarInfo("primary", "Principal", primary = true, colorHex = "#ff876f", writable = true))
        }

        override suspend fun listEvents(
            accountEmail: String,
            calendarId: String,
            timeMinMs: Long,
            timeMaxMs: Long,
            syncToken: String?,
        ): CalendarEventsPage {
            if (offline) throw DriveException.Offline()
            syncedAccounts += accountEmail
            listCalls += calendarId to syncToken
            calendarFailureOverride?.invoke(calendarId, syncToken)?.let { throw it }
            val accountEvents = if (syncToken != null && filterByTimeWindowWhenNoSyncToken) {
                emptyList()
            } else if (accountEmail == "work@example.com") {
                listOf(
                    GoogleCalendarEvent(
                        id = "work-1",
                        calendarId = calendarId,
                        title = "Team Sync",
                        startEpochMs = AgendaDate(2026, 12, 10).toLocalEpochMillis(10, 0),
                        endEpochMs = AgendaDate(2026, 12, 10).toLocalEpochMillis(11, 0),
                        allDay = false,
                    )
                )
            } else if (calendarId == "holidays@group.calendar.google.com") {
                listOf(
                    GoogleCalendarEvent(
                        id = "holiday-noel",
                        calendarId = calendarId,
                        title = "Noël",
                        startEpochMs = AgendaDate(2026, 12, 25).toEpochDay() * 86_400_000L,
                        endEpochMs = AgendaDate(2026, 12, 26).toEpochDay() * 86_400_000L,
                        allDay = true,
                    )
                )
            } else if (expandRecurringOnPull) {
                val base = remoteEvents.values.filter { it.calendarId == calendarId || it.calendarId == "primary" }
                base.flatMap { ev ->
                    if (!ev.recurrenceRule.isNullOrBlank()) {
                        listOf(
                            ev.copy(id = "${ev.id}_20261215T090000Z", calendarId = calendarId),
                            ev.copy(
                                id = "${ev.id}_20261222T090000Z",
                                calendarId = calendarId,
                                startEpochMs = ev.startEpochMs + 7 * 86_400_000L,
                                endEpochMs = ev.endEpochMs + 7 * 86_400_000L,
                            ),
                        )
                    } else {
                        listOf(ev.copy(calendarId = calendarId))
                    }
                }
            } else {
                remoteEvents.values
                    .filter { it.calendarId == calendarId || it.calendarId == "primary" }
                    .filter { ev ->
                        !filterByTimeWindowWhenNoSyncToken || (ev.endEpochMs >= timeMinMs && ev.startEpochMs <= timeMaxMs)
                    }
                    .map { it.copy(calendarId = calendarId) }
            }
            return CalendarEventsPage(accountEvents, nextSyncToken = "sync-${listCalls.size}")
        }

        override suspend fun upsertEvent(
            accountEmail: String,
            calendarId: String,
            existingEventId: String?,
            draft: GoogleCalendarEventDraft,
        ): GoogleCalendarEvent {
            if (offline) throw DriveException.Offline()
            val isTaskReminder = draft.privateExtendedProperties[NOTEELUS_EXT_KIND_KEY] == NOTEELUS_EXT_KIND_TASK_REMINDER
            val id = existingEventId
                ?: draft.deterministicEventId?.takeIf { it.isNotBlank() }
                ?: if (isTaskReminder) "grem-${nextReminderId++}" else "gcal-${nextId++}"
            lastDraftById[id] = draft
            val d = AgendaDate.parse(draft.dateIso)!!
            val endDate = draft.resolvedEndDate(d)
            val ev = GoogleCalendarEvent(
                id = id,
                calendarId = calendarId,
                title = draft.title,
                startEpochMs = if (draft.allDay) d.toEpochDay() * 86_400_000L else d.toLocalEpochMillis(draft.startHour, draft.startMinute),
                endEpochMs = if (draft.allDay) endDate.plusDays(1).toEpochDay() * 86_400_000L else endDate.toLocalEpochMillis(draft.endHour, draft.endMinute),
                allDay = draft.allDay,
                recurrenceRule = draft.recurrence.rrule,
            )
            if (isTaskReminder) {
                val taskKey = draft.privateExtendedProperties[NOTEELUS_EXT_TASK_KEY].orEmpty()
                val expected = defaultGoogleCalendarReminders(allDay = true).toSet()
                val hasDefaults = draft.reminders != null && expected.all { it in draft.reminders }
                taskReminderEvents[id] = GoogleCalendarTaskReminderEvent(
                    eventId = id,
                    calendarId = calendarId,
                    taskKey = taskKey,
                    title = draft.title,
                    dateIso = draft.dateIso,
                    hasDefaultReminders = hasDefaults,
                )
            } else {
                remoteEvents[id] = ev
            }
            return ev
        }

        override suspend fun deleteEvent(accountEmail: String, calendarId: String, eventId: String) {
            if (offline) throw DriveException.Offline()
            deletedIds += eventId
            remoteEvents.remove(eventId)
            taskReminderEvents.remove(eventId)
        }

        override suspend fun listTaskReminderEvents(
            accountEmail: String,
            calendarId: String,
        ): List<GoogleCalendarTaskReminderEvent> {
            if (offline) throw DriveException.Offline()
            return taskReminderEvents.values.filter { it.calendarId == calendarId || it.calendarId == "primary" }
        }
    }

    @BeforeTest
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder<NoteeDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        prefs = AgendaPreferences(InMemoryDeviceSettings())
        calAuth = FakeCalendarAuth()
        fakeApi = FakeCalendarApi()
        syncService = AgendaCalendarSyncService(
            calendarAuth = calAuth,
            driveAuth = FakeDriveAuth(),
            api = fakeApi,
            agendaDao = db.agendaDao(),
            preferences = prefs,
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
            },
        )
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    @Test
    fun queuesOfflineEditsAndFlushesOnNextSync() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val targetDate = AgendaDate(2026, 12, 10)

        offline = true
        val savedLocal = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Dentiste", targetDate.toIso(), 15, 0, 16, 0),
        )
        val localId = savedLocal.eventId
        assertTrue(localId.startsWith("local:"))
        val dirtyRows = db.agendaDao().dirtyCalendarEventsForAccount("perso@example.com")
        assertEquals(1, dirtyRows.size)
        assertEquals("UPSERT", dirtyRows.single().dirtyOp)

        // Back online: sync flushes dirty upsert and replaces local id with remote gcal-1
        offline = false
        syncService.syncForSpaces(listOf(space), targetDate)
        assertEquals(0, db.agendaDao().dirtyCalendarEventsForAccount("perso@example.com").size)
        assertEquals("Dentiste", fakeApi.remoteEvents["gcal-1"]?.title)
        assertNull(db.agendaDao().calendarEventByKey("perso@example.com", "primary", localId))
    }

    @Test
    fun syncsStandaloneCalendarAccountsAndSendsRecurrenceRule() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val targetDate = AgendaDate(2026, 12, 10)
        calAuth.addConnectedAccount("work@example.com")

        syncService.syncForSpaces(listOf(space), targetDate)
        assertTrue("perso@example.com" in fakeApi.syncedAccounts)
        assertTrue("work@example.com" in fakeApi.syncedAccounts)
        val cachedWork = db.agendaDao().calendarEventByKey("work@example.com", "primary", "work-1")
        assertEquals("Team Sync", cachedWork?.title)

        val savedCreated = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft(
                title = "Sport",
                dateIso = targetDate.toIso(),
                startHour = 18,
                startMinute = 0,
                endHour = 19,
                endMinute = 0,
                recurrence = AgendaEventRecurrence.Weekly,
            ),
            accountEmailOverride = "work@example.com",
        )
        val createdId = savedCreated.eventId
        assertEquals(AgendaEventRecurrence.Weekly, fakeApi.lastDraftById[createdId]?.recurrence)
        assertEquals("RRULE:FREQ=WEEKLY", db.agendaDao().calendarEventByKey("work@example.com", "primary", createdId)?.recurrenceRule)
    }

    @Test
    fun localDisconnectedEventLinkResolvesInRepository() = runTest {
        calAuth.disconnect("perso@example.com")
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Maison", spaceId = spaceId))
        val noteId = db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Devis Plombier", content = ""))
        val note = db.noteDao().getNoteById(noteId).first()!!

        val targetDate = AgendaDate(2026, 12, 15)
        val saved = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Plombier", targetDate.toIso(), 9, 0, 11, 0),
        )
        assertEquals("local", saved.calendarId)

        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())
        repo.linkNoteToCalendarEvent(spaceId, saved.calendarId, saved.eventId, note.uuid)

        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday(), today = targetDate).first()
        val evView = snap.eventsByDay[targetDate.toIso()].orEmpty().single()
        assertEquals(noteId, evView.linkedNoteId)
        assertEquals("Devis Plombier", evView.linkedNoteTitle)
    }

    @Test
    fun offlineEventLinkMigratesToRemoteIdOnSync() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Maison", spaceId = spaceId))
        val noteId = db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Devis Plombier", content = ""))
        val note = db.noteDao().getNoteById(noteId).first()!!

        val targetDate = AgendaDate(2026, 12, 15)
        offline = true
        val saved = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Plombier", targetDate.toIso(), 9, 0, 11, 0),
        )
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())
        repo.linkNoteToCalendarEvent(spaceId, saved.calendarId, saved.eventId, note.uuid)

        val beforeSync = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday()).first()
        assertEquals(noteId, beforeSync.eventsByDay[targetDate.toIso()].orEmpty().single().linkedNoteId)

        offline = false
        syncService.syncForSpaces(listOf(space), targetDate)

        val afterSync = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday()).first()
        val syncedEvent = afterSync.eventsByDay[targetDate.toIso()].orEmpty().single()
        assertEquals("gcal-1", syncedEvent.event.eventId)
        assertEquals(noteId, syncedEvent.linkedNoteId)
        assertEquals("Devis Plombier", syncedEvent.linkedNoteTitle)
    }

    @Test
    fun legacyPrimaryLinkResolvesOnLocalEventAndUnlinkClearsIt() = runTest {
        calAuth.disconnect("perso@example.com")
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Maison", spaceId = spaceId))
        val noteId = db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Checklist", content = ""))
        val note = db.noteDao().getNoteById(noteId).first()!!

        val targetDate = AgendaDate(2026, 12, 15)
        val saved = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Plombier", targetDate.toIso(), 9, 0, 11, 0),
        )
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())
        // Simulate legacy link saved with "primary" for a "local" event
        repo.linkNoteToCalendarEvent(spaceId, "primary", saved.eventId, note.uuid)

        val withLegacyLink = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday()).first()
        assertEquals(noteId, withLegacyLink.eventsByDay[targetDate.toIso()].orEmpty().single().linkedNoteId)

        // Unlinking with "local" must clear the legacy "primary" link too
        repo.linkNoteToCalendarEvent(spaceId, "local", saved.eventId, null)
        val afterUnlink = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday()).first()
        val clearedEvent = afterUnlink.eventsByDay[targetDate.toIso()].orEmpty().single()
        assertNull(clearedEvent.linkedNoteId)
        assertNull(clearedEvent.linkedNoteTitle)
    }

    @Test
    fun primaryFallbackMigratesToRealEmailCalendarIdWithoutDuplicate() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Maison", spaceId = spaceId))
        val noteId = db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Dégats des eaux", content = ""))
        val note = db.noteDao().getNoteById(noteId).first()!!
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())
        val targetDate = AgendaDate(2026, 12, 15)

        // Create event while offline with empty calendar cache -> falls back to "primary"
        offline = true
        val saved = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Plombier", targetDate.toIso(), 9, 0, 11, 0),
        )
        assertEquals("primary", saved.calendarId)
        repo.linkNoteToCalendarEvent(spaceId, saved.calendarId, saved.eventId, note.uuid)
        val taskUuid = repo.addBoardTask(spaceId, "Dégats", dueDateIso = targetDate.toIso())
        repo.linkEventToTask(taskUuid, saved.calendarId, saved.eventId)

        // Now go online where Google reports the real primary calendar ID = account email & green color
        offline = false
        fakeApi.calendarsOverride = {
            listOf(GoogleCalendarInfo("perso@example.com", "Principal", primary = true, colorHex = "#6ab04c", writable = true))
        }
        syncService.syncForSpaces(listOf(space), targetDate)

        // Zero duplicates, legacy "primary" row removed, migrated to perso@example.com with note + task links
        val cachedRows = db.agendaDao().calendarEventsForAccount("perso@example.com")
        assertEquals(1, cachedRows.size)
        assertEquals("perso@example.com", cachedRows.single().calendarId)
        assertEquals("#6ab04c", cachedRows.single().colorHex)
        assertNull(db.agendaDao().calendarEventByKey("perso@example.com", "primary", "gcal-1"))

        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday(), today = targetDate).first()
        val dayEvents = snap.eventsByDay[targetDate.toIso()].orEmpty()
        assertEquals(1, dayEvents.size)
        assertEquals("Plombier", dayEvents.single().event.title)
        assertEquals(noteId, dayEvents.single().linkedNoteId)
        val updatedTask = snap.boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals("perso@example.com", updatedTask.task.linkedEventCalendarId)
        assertEquals("gcal-1", updatedTask.task.linkedEventId)
    }

    @Test
    fun disconnectedLocalEventMigratesToGoogleWithoutLeavingLocalDuplicate() = runTest {
        calAuth.disconnect("perso@example.com")
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Maison", spaceId = spaceId))
        val noteId = db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Devis", content = ""))
        val note = db.noteDao().getNoteById(noteId).first()!!
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())
        val targetDate = AgendaDate(2026, 12, 15)

        val localSaved = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Plombier", targetDate.toIso(), 9, 0, 11, 0),
        )
        assertEquals("local", localSaved.calendarId)
        repo.linkNoteToCalendarEvent(spaceId, "local", localSaved.eventId, note.uuid)
        val localRow = db.agendaDao().calendarEventByKey("", "local", localSaved.eventId)!!

        // Connect Google Calendar and edit the event
        calAuth.addConnectedAccount("perso@example.com")
        fakeApi.calendarsOverride = {
            listOf(GoogleCalendarInfo("perso@example.com", "Principal", primary = true, colorHex = "#6ab04c", writable = true))
        }
        val edited = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = localRow,
            draft = GoogleCalendarEventDraft("Plombier", targetDate.toIso(), 9, 30, 11, 30),
        )
        assertEquals("perso@example.com", edited.calendarId)
        assertEquals("gcal-1", edited.eventId)
        assertNull(db.agendaDao().calendarEventByKey("", "local", localSaved.eventId))

        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, targetDate.weekStartMonday(), today = targetDate).first()
        val dayEvents = snap.eventsByDay[targetDate.toIso()].orEmpty()
        assertEquals(1, dayEvents.size)
        assertEquals(noteId, dayEvents.single().linkedNoteId)
    }

    @Test
    fun unselectedCalendarCacheIsCleanedAndRecurringMasterNotDuplicated() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val targetDate = AgendaDate(2026, 12, 15)

        fakeApi.calendarsOverride = {
            listOf(
                GoogleCalendarInfo("perso@example.com", "Principal", primary = true, colorHex = "#6ab04c", writable = true),
                GoogleCalendarInfo("holidays@group.calendar.google.com", "Jours fériés", primary = false, colorHex = "#4f86f7", writable = false),
            )
        }
        fakeApi.expandRecurringOnPull = true
        val created = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft(
                title = "Hebdo",
                dateIso = targetDate.toIso(),
                startHour = 9,
                startMinute = 0,
                endHour = 10,
                endMinute = 0,
                recurrence = AgendaEventRecurrence.Weekly,
            ),
        )
        // Expanded instances replaced master row so first day isn't duplicated
        assertTrue(created.eventId.startsWith("gcal-1_"))
        assertNull(db.agendaDao().calendarEventByKey("perso@example.com", "perso@example.com", "gcal-1"))

        syncService.syncForSpaces(listOf(space), targetDate)
        assertTrue(db.agendaDao().calendarEventsForCalendar("perso@example.com", "holidays@group.calendar.google.com").isNotEmpty())

        // Uncheck secondary calendar and sync again -> its cached events are removed
        prefs.setSelectedCalendarIds("perso@example.com", setOf("perso@example.com"))
        syncService.syncForSpaces(listOf(space), targetDate)
        assertEquals(0, db.agendaDao().calendarEventsForCalendar("perso@example.com", "holidays@group.calendar.google.com").size)
    }

    @Test
    fun navigatingOutsideSyncedWindowBackfillsMissingDecemberEvent() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        fakeApi.filterByTimeWindowWhenNoSyncToken = true

        val decDate = AgendaDate(2026, 12, 18)
        fakeApi.remoteEvents["rdv-dec"] = GoogleCalendarEvent(
            id = "rdv-dec",
            calendarId = "primary",
            title = "RDV Décembre",
            startEpochMs = decDate.toLocalEpochMillis(14, 0),
            endEpochMs = decDate.toLocalEpochMillis(15, 0),
            allDay = false,
        )

        // Initial sync in April misses December (> 180 days ahead)
        val aprilDate = AgendaDate(2026, 4, 1)
        syncService.syncForSpaces(listOf(space), aprilDate)
        assertNull(db.agendaDao().calendarEventByKey("perso@example.com", "primary", "rdv-dec"))

        // Navigating to December triggers targeted window backfill even though syncToken already exists
        syncService.syncForSpaces(listOf(space), decDate)
        val decEvent = db.agendaDao().calendarEventByKey("perso@example.com", "primary", "rdv-dec")
        assertEquals("RDV Décembre", decEvent?.title)
    }

    @Test
    fun legacyTokenWithoutSyncedWindowTriggersFreshFullPull() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        fakeApi.filterByTimeWindowWhenNoSyncToken = true

        val decDate = AgendaDate(2026, 12, 20)
        fakeApi.remoteEvents["rdv-dec"] = GoogleCalendarEvent(
            id = "rdv-dec",
            calendarId = "primary",
            title = "Réunion Fin d'Année",
            startEpochMs = decDate.toLocalEpochMillis(10, 0),
            endEpochMs = decDate.toLocalEpochMillis(11, 0),
            allDay = false,
        )
        // Simulate upgraded user with old syncToken but no recorded synced window
        prefs.setCalendarSyncToken("perso@example.com", "primary", "legacy-token")
        prefs.setCalendarSyncedWindow("perso@example.com", "primary", null, null)

        syncService.syncForSpaces(listOf(space), decDate)
        assertEquals("Réunion Fin d'Année", db.agendaDao().calendarEventByKey("perso@example.com", "primary", "rdv-dec")?.title)
        assertTrue(prefs.calendarSyncedWindow("perso@example.com", "primary") != null)
    }

    @Test
    fun perCalendarFailureDoesNotBlockOthersAndHttp400ResetsSyncToken() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val decDate = AgendaDate(2026, 12, 15)

        fakeApi.calendarsOverride = {
            listOf(
                GoogleCalendarInfo("broken@cal", "Cassé", primary = false, writable = false),
                GoogleCalendarInfo("primary", "Principal", primary = true, writable = true),
            )
        }
        fakeApi.remoteEvents["ev-1"] = GoogleCalendarEvent(
            id = "ev-1",
            calendarId = "primary",
            title = "Dentiste",
            startEpochMs = decDate.toLocalEpochMillis(9, 0),
            endEpochMs = decDate.toLocalEpochMillis(10, 0),
            allDay = false,
        )
        prefs.setCalendarSyncToken("perso@example.com", "primary", "bad-token")
        prefs.setCalendarSyncedWindow("perso@example.com", "primary", decDate.minusDays(90).toEpochDay(), decDate.plusDays(180).toEpochDay())

        fakeApi.calendarFailureOverride = { calId, token ->
            when {
                calId == "broken@cal" -> DriveException.Http(500, "boom")
                calId == "primary" && token == "bad-token" -> DriveException.Http(400, "invalid_sync_token")
                else -> null
            }
        }

        syncService.syncForSpaces(listOf(space), decDate)
        assertEquals("Dentiste", db.agendaDao().calendarEventByKey("perso@example.com", "primary", "ev-1")?.title)
        assertTrue(syncService.syncState.value is AgendaCalendarSyncStatus.Synced)
    }

    @Test
    fun forceFullRefreshClearsTokensAndPullsAgain() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val targetDate = AgendaDate(2026, 12, 15)

        syncService.syncForSpaces(listOf(space), targetDate)
        fakeApi.listCalls.clear()

        syncService.syncForSpaces(listOf(space), targetDate, forceFullRefresh = true)
        assertEquals(listOf<Pair<String, String?>>("primary" to null), fakeApi.listCalls)
    }

    @Test
    fun newEventsAttachDefaultDayBeforeAndSameDayPopupAndEmailReminders() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val targetDate = AgendaDate(2026, 12, 18)

        // Timed event at 14:00 -> J-1 (1440) + Jour J (60) for both popup & email
        val timedRef = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Dentiste", targetDate.toIso(), 14, 0, 15, 0, allDay = false),
        )
        assertEquals(
            listOf(
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, 1440),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, 1440),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, 60),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, 60),
            ),
            fakeApi.lastDraftById[timedRef.eventId]?.reminders,
        )

        // Early timed event at 00:30 -> same-day reminder clamped to 30 min (stays on same day)
        val earlyRef = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Vol", targetDate.toIso(), 0, 30, 2, 0, allDay = false),
        )
        assertEquals(
            listOf(
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, 1440),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, 1440),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, 30),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, 30),
            ),
            fakeApi.lastDraftById[earlyRef.eventId]?.reminders,
        )

        // All-day event -> J-1 09:00 (900) + Jour J 00:00 (0) for both popup & email
        val allDayRef = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Anniversaire", targetDate.toIso(), allDay = true),
        )
        assertEquals(
            listOf(
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, 900),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, 900),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Popup, 0),
                GoogleCalendarReminder(GoogleCalendarReminderMethod.Email, 0),
            ),
            fakeApi.lastDraftById[allDayRef.eventId]?.reminders,
        )

        // Editing an existing remote event without explicit reminders leaves reminders null (preserves existing)
        val existingRow = db.agendaDao().calendarEventByKey("perso@example.com", timedRef.calendarId, timedRef.eventId)!!
        syncService.createOrUpdateEvent(
            space = space,
            existingEvent = existingRow,
            draft = GoogleCalendarEventDraft("Dentiste (déplacé)", targetDate.toIso(), 16, 0, 17, 0, allDay = false),
        )
        assertNull(fakeApi.lastDraftById[timedRef.eventId]?.reminders)

        // Offline-created event flushed on reconnect still gets default popup + email reminders
        offline = true
        val offlineRef = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Notaire", targetDate.toIso(), 11, 0, 12, 0, allDay = false),
        )
        assertTrue(offlineRef.eventId.startsWith("local:"))
        offline = false
        syncService.syncForSpaces(listOf(space), targetDate)
        val flushedId = fakeApi.remoteEvents.entries.first { it.value.title == "Notaire" }.key
        assertEquals(4, fakeApi.lastDraftById[flushedId]?.reminders?.size)

        // Disabling default Google reminders omits reminders on newly created events
        prefs.setGoogleRemindersEnabled(false)
        val quietRef = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Sans alerte", targetDate.toIso(), 10, 0, 11, 0, allDay = false),
        )
        assertNull(fakeApi.lastDraftById[quietRef.eventId]?.reminders)
    }

    @Test
    fun eventPayloadJsonEncodesRemindersAndFiltersTaskReminderShadowEvents() {
        val draft = GoogleCalendarEventDraft(
            title = "☑ Renouveler carte d'identité",
            dateIso = "2026-12-18",
            allDay = true,
            reminders = defaultGoogleCalendarReminders(allDay = true),
            transparent = true,
            privateExtendedProperties = mapOf(
                NOTEELUS_EXT_KIND_KEY to NOTEELUS_EXT_KIND_TASK_REMINDER,
                NOTEELUS_EXT_TASK_KEY to "task:abc",
            ),
        )
        val jsonObj = Json.parseToJsonElement(buildEventPayloadJson(draft)).jsonObject
        assertEquals("transparent", jsonObj["transparency"]?.jsonPrimitive?.content)
        val remindersObj = jsonObj["reminders"]!!.jsonObject
        assertFalse(remindersObj["useDefault"]!!.jsonPrimitive.boolean)
        val overrides = remindersObj["overrides"]!!.jsonArray.map {
            val o = it.jsonObject
            o["method"]!!.jsonPrimitive.content to o["minutes"]!!.jsonPrimitive.int
        }
        assertEquals(
            listOf("popup" to 900, "email" to 900, "popup" to 0, "email" to 0),
            overrides,
        )
        val extPriv = jsonObj["extendedProperties"]!!.jsonObject["private"]!!.jsonObject
        assertEquals(NOTEELUS_EXT_KIND_TASK_REMINDER, extPriv[NOTEELUS_EXT_KIND_KEY]?.jsonPrimitive?.content)
        assertEquals("task:abc", extPriv[NOTEELUS_EXT_TASK_KEY]?.jsonPrimitive?.content)

        // parseEventsListResponse must ignore shadow task-reminder events while keeping real RDVs
        val responseBody = """
            {
              "items": [
                {
                  "id": "shadow-1",
                  "summary": "☑ Impôts",
                  "start": { "date": "2026-12-18" },
                  "end": { "date": "2026-12-19" },
                  "extendedProperties": { "private": { "noteelusKind": "task_reminder", "noteelusTaskKey": "task:1" } }
                },
                {
                  "id": "real-1",
                  "summary": "Dentiste",
                  "start": { "date": "2026-12-18" },
                  "end": { "date": "2026-12-19" }
                }
              ]
            }
        """.trimIndent()
        val parsed = parseEventsListResponse("primary", responseBody)
        assertEquals(listOf("real-1"), parsed.events.map { it.id })
    }

    @Test
    fun syncTaskRemindersCreatesUpdatesAndDeletesShadowGoogleAgendaReminders() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())

        val futureTaskDate = AgendaDate(2026, 12, 18)
        val futureSubDate = AgendaDate(2026, 12, 20)
        val taskUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Carte d'identité",
            dueDateIso = futureTaskDate.toIso(),
            remindersEnabled = true,
            subtasks = listOf(
                AgendaSubtask(id = "sub-1", title = "Photo d'identité", dueDateIso = futureSubDate.toIso(), remindersEnabled = true),
                AgendaSubtask(id = "sub-2", title = "Sans date", dueDateIso = null, remindersEnabled = true),
                AgendaSubtask(id = "sub-legacy", title = "Ancienne sous-tâche sans rappel", dueDateIso = futureSubDate.toIso(), remindersEnabled = false),
            ),
        )
        // Legacy/opted-out scheduled task must NOT retroactively create a Google Calendar shadow reminder
        repo.addBoardTask(spaceId = spaceId, title = "Ancienne tâche", dueDateIso = futureTaskDate.toIso(), remindersEnabled = false)
        // Unscheduled task should not create a Google Calendar shadow reminder
        repo.addBoardTask(spaceId = spaceId, title = "Idée sans date", dueDateIso = null, remindersEnabled = true)
        // Completed task should not create a shadow reminder
        val doneUuid = repo.addBoardTask(spaceId = spaceId, title = "Déjà fait", dueDateIso = futureTaskDate.toIso(), remindersEnabled = true)
        repo.toggleTaskDone(doneUuid)

        syncService.syncForSpaces(listOf(space), futureTaskDate)

        // Exactly 2 shadow reminders: main task + scheduled subtask
        assertEquals(2, fakeApi.taskReminderEvents.size)
        val taskShadow = fakeApi.taskReminderEvents.values.single { it.taskKey == "task:$taskUuid" }
        val subShadow = fakeApi.taskReminderEvents.values.single { it.taskKey == "sub:$taskUuid:sub-1" }
        assertEquals("☑ Carte d'identité", taskShadow.title)
        assertEquals(futureTaskDate.toIso(), taskShadow.dateIso)
        assertTrue(taskShadow.hasDefaultReminders)
        assertEquals("☑ Photo d'identité (Carte d'identité)", subShadow.title)
        assertEquals(futureSubDate.toIso(), subShadow.dateIso)
        assertTrue(subShadow.hasDefaultReminders)
        // Shadow reminders must not pollute cached RDV events
        assertEquals(0, db.agendaDao().calendarEventsForAccount("perso@example.com").size)

        // Updating title/date patches the existing shadow event ID without duplicating
        val newDate = AgendaDate(2026, 12, 22)
        repo.updateBoardTask(
            taskUuid = taskUuid,
            title = "Passeport",
            status = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus.TODO,
            priority = false,
            dueDateIso = newDate.toIso(),
            subtasks = listOf(AgendaSubtask(id = "sub-1", title = "Photo d'identité", done = true, dueDateIso = futureSubDate.toIso())),
        )
        syncService.syncTaskRemindersForSpaces(listOf(space))
        assertEquals(1, fakeApi.taskReminderEvents.size)
        val updatedShadow = fakeApi.taskReminderEvents[taskShadow.eventId]!!
        assertEquals("☑ Passeport", updatedShadow.title)
        assertEquals(newDate.toIso(), updatedShadow.dateIso)
        assertTrue(subShadow.eventId in fakeApi.deletedIds)

        // Completing the main task deletes its shadow reminder too
        repo.toggleTaskDone(taskUuid)
        syncService.syncTaskRemindersForSpaces(listOf(space))
        assertEquals(0, fakeApi.taskReminderEvents.size)
        assertTrue(taskShadow.eventId in fakeApi.deletedIds)
    }

    @Test
    fun buildEventPayloadJsonSerializesMultiDayAllDayAndTimedEvents() {
        val allDayDraft = GoogleCalendarEventDraft(
            title = "Vacances d'hiver",
            dateIso = "2026-12-20",
            endDateIso = "2026-12-28",
            allDay = true,
        )
        val allDayObj = Json.parseToJsonElement(buildEventPayloadJson(allDayDraft)).jsonObject
        assertEquals("2026-12-20", allDayObj["start"]!!.jsonObject["date"]!!.jsonPrimitive.content)
        // Google Calendar all-day end.date is exclusive (2026-12-28 inclusive -> 2026-12-29)
        assertEquals("2026-12-29", allDayObj["end"]!!.jsonObject["date"]!!.jsonPrimitive.content)

        val timedDraft = GoogleCalendarEventDraft(
            title = "Vol de nuit",
            dateIso = "2026-12-20",
            endDateIso = "2026-12-21",
            startHour = 22,
            startMinute = 15,
            endHour = 6,
            endMinute = 45,
            allDay = false,
        )
        val timedObj = Json.parseToJsonElement(buildEventPayloadJson(timedDraft)).jsonObject
        val expectedStartUtc = AgendaDate.formatRfc3339Utc(AgendaDate(2026, 12, 20).toLocalEpochMillis(22, 15))
        val expectedEndUtc = AgendaDate.formatRfc3339Utc(AgendaDate(2026, 12, 21).toLocalEpochMillis(6, 45))
        assertEquals(expectedStartUtc, timedObj["start"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
        assertEquals(expectedEndUtc, timedObj["end"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
    }

    @Test
    fun multiDayEventCoversEveryDayInWeekSnapshotAndFlushesOfflineSpan() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())

        offline = true
        val saved = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft(
                title = "Vacances ski",
                dateIso = "2026-12-21",
                endDateIso = "2026-12-25",
                allDay = true,
            ),
        )

        val cachedOffline = db.agendaDao().calendarEventsForAccount("perso@example.com").single()
        assertEquals(AgendaDate(2026, 12, 21) to AgendaDate(2026, 12, 25), cachedOffline.inclusiveDateSpan())
        assertEquals(5, cachedOffline.spanDayCount())

        val weekStart = AgendaDate(2026, 12, 21)
        val snapshot = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        for (dayOffset in 0..4) {
            val dayIso = weekStart.plusDays(dayOffset).toIso()
            assertEquals(
                listOf("Vacances ski"),
                snapshot.eventsByDay[dayIso].orEmpty().map { it.event.title },
                "Expected vacation on $dayIso",
            )
        }
        assertTrue(snapshot.eventsByDay["2026-12-26"].orEmpty().isEmpty(), "Exclusive end day must not include event")

        // Reconnect and flush dirty multi-day event to Google Calendar
        offline = false
        syncService.syncForSpaces(listOf(space), weekStart)
        val flushedDraft = fakeApi.lastDraftById.values.single()
        assertEquals("2026-12-21", flushedDraft.dateIso)
        assertEquals("2026-12-25", flushedDraft.endDateIso)
        assertTrue(flushedDraft.allDay)
        val synced = db.agendaDao().calendarEventsForAccount("perso@example.com").single()
        assertEquals(AgendaDate(2026, 12, 21) to AgendaDate(2026, 12, 25), synced.inclusiveDateSpan())
        assertEquals(5, synced.spanDayCount())
        assertNull(synced.dirtyOp)
        assertTrue(synced.eventId != saved.eventId)
    }

    @Test
    fun syncTaskRemindersUsesDeterministicIdsDeletesNonDeterministicAndCleansUpWhenDisabled() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val repo = AgendaRepository(db.agendaDao(), db.noteDao(), db.folderDao(), db.containerDao())

        val targetDate = AgendaDate(2026, 12, 18)
        val parentUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Carte d'identité renouvellement",
            dueDateIso = null,
            remindersEnabled = true,
            subtasks = listOf(
                AgendaSubtask(id = "sub-1", title = "Photos d'identité", dueDateIso = targetDate.toIso(), remindersEnabled = true),
            ),
        )
        // A separate task with the same short subtask title under a different parent keeps its own independent reminder
        val otherParentUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Passeport",
            dueDateIso = null,
            remindersEnabled = true,
            subtasks = listOf(
                AgendaSubtask(id = "sub-2", title = "Photos d'identité", dueDateIso = targetDate.toIso(), remindersEnabled = true),
            ),
        )

        val subKey = "sub:$parentUuid:sub-1"
        val otherSubKey = "sub:$otherParentUuid:sub-2"
        val detId = deterministicTaskReminderEventId(subKey)
        val otherDetId = deterministicTaskReminderEventId(otherSubKey)
        assertTrue(detId.length in 5..1024)
        assertTrue(detId.all { it in '0'..'9' || it in 'a'..'v' }, "Must be valid RFC 2938 base32hex: $detId")

        // Pre-seed an obsolete orphan shadow event + a non-deterministic duplicate for subKey
        fakeApi.taskReminderEvents["orphan-bare-id"] = GoogleCalendarTaskReminderEvent(
            eventId = "orphan-bare-id",
            calendarId = "primary",
            taskKey = "task:removed",
            title = "☑ Ancienne tâche",
            dateIso = targetDate.toIso(),
            hasDefaultReminders = true,
        )
        fakeApi.taskReminderEvents["dup-random-id"] = GoogleCalendarTaskReminderEvent(
            eventId = "dup-random-id",
            calendarId = "primary",
            taskKey = subKey,
            title = "☑ Photos d'identité (Carte d'identité renouvellement)",
            dateIso = targetDate.toIso(),
            hasDefaultReminders = true,
        )
        fakeApi.taskReminderEvents[detId] = GoogleCalendarTaskReminderEvent(
            eventId = detId,
            calendarId = "primary",
            taskKey = subKey,
            title = "☑ Photos d'identité (Carte d'identité renouvellement)",
            dateIso = targetDate.toIso(),
            hasDefaultReminders = true,
        )

        syncService.syncForSpaces(listOf(space), targetDate)

        // Only the deterministic shadow events remain; orphan and non-deterministic duplicate are deleted
        assertEquals(setOf(detId, otherDetId), fakeApi.taskReminderEvents.keys)
        assertEquals("☑ Photos d'identité (Carte d'identité renouvellement)", fakeApi.taskReminderEvents[detId]?.title)
        assertEquals("☑ Photos d'identité (Passeport)", fakeApi.taskReminderEvents[otherDetId]?.title)
        assertTrue("orphan-bare-id" in fakeApi.deletedIds)
        assertTrue("dup-random-id" in fakeApi.deletedIds)

        // Disabling Google Calendar default reminders cleans up existing shadow events on next sync
        prefs.setGoogleRemindersEnabled(false)
        syncService.syncTaskRemindersForSpaces(listOf(space))
        assertEquals(0, fakeApi.taskReminderEvents.size)
        assertTrue(detId in fakeApi.deletedIds)
        assertTrue(otherDetId in fakeApi.deletedIds)
    }

    @Test
    fun deterministicUpsertFallsBackToConfirmedPatchOnHttp409() = runTest {
        val methods = mutableListOf<HttpMethod>()
        val urls = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val detId = deterministicTaskReminderEventId("sub:abc:1")
        val client = GoogleCalendarClient(
            http = HttpClient(MockEngine { request ->
                methods += request.method
                urls += request.url.encodedPath
                bodies += (request.body as TextContent).text
                if (request.method == HttpMethod.Post) {
                    respond(
                        content = """{"error":{"code":409,"message":"The requested identifier already exists."}}""",
                        status = HttpStatusCode.Conflict,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                } else {
                    respond(
                        content = """{"id":"$detId","summary":"☑ Photos d'identité","start":{"date":"2026-12-18"},"end":{"date":"2026-12-19"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            }),
            auth = calAuth,
        )

        val res = client.upsertEvent(
            accountEmail = "perso@example.com",
            calendarId = "primary",
            existingEventId = null,
            draft = GoogleCalendarEventDraft(
                title = "☑ Photos d'identité",
                dateIso = "2026-12-18",
                allDay = true,
                deterministicEventId = detId,
            ),
        )
        assertEquals(detId, res.id)
        assertEquals(listOf(HttpMethod.Post, HttpMethod.Patch), methods)
        assertTrue(urls[1].endsWith("/events/$detId"))
        assertTrue(bodies[0].contains("\"id\":\"$detId\""))
        assertTrue(bodies[1].contains("\"status\":\"confirmed\""))
    }
}
