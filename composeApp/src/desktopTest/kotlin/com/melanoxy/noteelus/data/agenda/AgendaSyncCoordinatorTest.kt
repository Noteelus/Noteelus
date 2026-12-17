package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.drive.DRIVE_KIND
import com.melanoxy.noteelus.data.drive.DRIVE_KIND_AGENDA
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.drive.SpaceSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.syncUuid
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class AgendaSyncCoordinatorTest {

    private lateinit var db: NoteeDatabase
    private lateinit var scope: CoroutineScope
    private var nowMs = 1_797_400_000_000L
    private val testClock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
    }

    private class FakeCalAuth : CalendarAuth {
        private val map = MutableStateFlow<Map<String, CalendarAccountState>>(
            mapOf("perso@example.com" to CalendarAccountState.Connected("perso@example.com"))
        )
        override val accounts: StateFlow<Map<String, CalendarAccountState>> = map.asStateFlow()
        override suspend fun connect(email: String): Boolean = true
        override suspend fun disconnect(email: String) {
            map.value = map.value - email.lowercase()
        }
        override suspend fun accessToken(email: String, forceRefresh: Boolean): String? = "tok"
    }

    private class FakeDriveAuth(initial: DriveAccount = DriveAccount.SignedIn("perso@example.com")) : DriveAuth {
        override val account = MutableStateFlow(initial)
        override suspend fun accessToken(forceRefresh: Boolean): String = "drive-tok"
        override suspend fun signIn() {}
        override suspend fun signOut() {}
    }

    @BeforeTest
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder<NoteeDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun executesDrivePullBeforeCalendarAndTasksThenSingleDrivePush() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        db.driveDao().upsertSpaceSyncRow(
            SpaceSyncEntity(
                uuid = space.syncUuid,
                fileId = "folder-space-1",
                name = space.name,
                color = "Default",
                deleted = false,
                accountKey = "",
            )
        )

        val trace = mutableListOf<String>()
        var driveAgendaJson = """{"schemaVersion":2,"tasks":[{"uuid":"task-from-drive","title":"Tâche Drive","boardStatus":"TODO","dueDateIso":"2026-12-20","updatedAt":1000,"remindersEnabled":true}]}"""
        var revCounter = 1
        var driveUploads = 0

        val driveHttp = HttpClient(MockEngine { req ->
            val path = req.url.encodedPath
            when {
                req.method == HttpMethod.Get && path.endsWith("/files") -> {
                    trace += "drive:list"
                    respond(
                        content = """{"files":[{"id":"agenda-file-1","name":"agenda.json","parents":["folder-space-1"],"trashed":false,"headRevisionId":"rev-$revCounter","modifiedTime":"2026-12-17T10:00:00Z","createdTime":"2026-12-12T10:00:00Z","appProperties":{"$DRIVE_KIND":"$DRIVE_KIND_AGENDA"}}]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                req.method == HttpMethod.Get && path.endsWith("/files/agenda-file-1") && req.url.parameters["alt"] == "media" -> {
                    trace += "drive:download"
                    respond(
                        content = driveAgendaJson,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                req.method == HttpMethod.Get && path.endsWith("/files/agenda-file-1") -> {
                    respond(
                        content = """{"id":"agenda-file-1","name":"agenda.json","parents":["folder-space-1"],"trashed":false,"headRevisionId":"rev-$revCounter","modifiedTime":"2026-12-17T10:00:00Z","createdTime":"2026-12-12T10:00:00Z","appProperties":{"$DRIVE_KIND":"$DRIVE_KIND_AGENDA"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                req.method == HttpMethod.Patch -> {
                    driveUploads++
                    revCounter++
                    trace += "drive:upload#$driveUploads"
                    respond(
                        content = """{"id":"agenda-file-1","name":"agenda.json","parents":["folder-space-1"],"trashed":false,"headRevisionId":"rev-$revCounter","modifiedTime":"2026-12-17T10:01:00Z","createdTime":"2026-12-12T10:00:00Z","appProperties":{"$DRIVE_KIND":"$DRIVE_KIND_AGENDA"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        })

        val driveAuth = FakeDriveAuth()
        val calAuth = FakeCalAuth()
        val syncLog = AgendaSyncLog(clock = testClock)
        val driveSync = AgendaDriveSyncService(
            auth = driveAuth,
            drive = DriveClient(driveHttp, driveAuth),
            database = db,
            clock = testClock,
            syncLog = syncLog,
        )

        val calApi = object : CalendarApiClient {
            override suspend fun listCalendars(accountEmail: String): List<GoogleCalendarInfo> {
                trace += "cal:listCalendars"
                return listOf(GoogleCalendarInfo(id = "perso@example.com", summary = "Perso", primary = true, writable = true))
            }
            override suspend fun listEvents(
                accountEmail: String,
                calendarId: String,
                timeMinMs: Long,
                timeMaxMs: Long,
                syncToken: String?,
            ): CalendarEventsPage {
                trace += "cal:listEvents"
                return CalendarEventsPage(emptyList(), nextSyncToken = "tok-1")
            }
            override suspend fun upsertEvent(
                accountEmail: String,
                calendarId: String,
                existingEventId: String?,
                draft: GoogleCalendarEventDraft,
            ): GoogleCalendarEvent {
                trace += "cal:upsertReminder:${draft.title}"
                return GoogleCalendarEvent(
                    id = draft.deterministicEventId ?: "ev-1",
                    calendarId = calendarId,
                    title = draft.title,
                    startEpochMs = 0L,
                    endEpochMs = 86_400_000L,
                    allDay = true,
                )
            }
            override suspend fun deleteEvent(accountEmail: String, calendarId: String, eventId: String) {
                trace += "cal:delete:$eventId"
            }
            override suspend fun listTaskReminderEvents(accountEmail: String, calendarId: String): List<GoogleCalendarTaskReminderEvent> {
                trace += "cal:listTaskReminders"
                return emptyList()
            }
        }
        val calSync = AgendaCalendarSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = calApi,
            agendaDao = db.agendaDao(),
            preferences = AgendaPreferences(InMemoryDeviceSettings()),
            clock = testClock,
            syncLog = syncLog,
        )

        val tasksApi = object : GoogleTasksApiClient {
            override suspend fun listTasks(accountEmail: String, taskListId: String): List<GoogleTaskItem> {
                trace += "tasks:list"
                return emptyList()
            }
            override suspend fun insertTask(accountEmail: String, draft: GoogleTaskDraft, taskListId: String): GoogleTaskItem {
                trace += "tasks:insert:${draft.title}"
                return GoogleTaskItem(id = "gt-1", title = draft.title, notes = draft.notes, dueIso = draft.dueIso, updatedMs = nowMs)
            }
            override suspend fun patchTask(accountEmail: String, googleTaskId: String, draft: GoogleTaskDraft, taskListId: String): GoogleTaskItem {
                trace += "tasks:patch:$googleTaskId"
                return GoogleTaskItem(id = googleTaskId, title = draft.title, notes = draft.notes, dueIso = draft.dueIso, updatedMs = nowMs)
            }
            override suspend fun deleteTask(accountEmail: String, googleTaskId: String, taskListId: String) {
                trace += "tasks:delete:$googleTaskId"
            }
        }
        val tasksSync = AgendaGoogleTasksSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = tasksApi,
            agendaDao = db.agendaDao(),
            clock = testClock,
            syncLog = syncLog,
        )

        var convergedCalls = 0
        val coordinator = AgendaSyncCoordinator(
            driveSync = driveSync,
            calendarSync = calSync,
            tasksSync = tasksSync,
            spaceDao = db.spaceDao(),
            scope = scope,
            clock = testClock,
            syncLog = syncLog,
            onAgendaConverged = { convergedCalls++ },
        )

        coordinator.syncNow(listOf(space))

        // Strict causal ordering: Drive pull -> Calendar (+ sees Drive task!) -> Tasks (+ inserts Drive task!) -> final Drive push
        val drivePullIdx = trace.indexOf("drive:download")
        val calRemindersIdx = trace.indexOf("cal:listTaskReminders")
        val tasksListIdx = trace.indexOf("tasks:list")
        val finalDriveUploadIdx = trace.indexOf("drive:upload#1")
        assertTrue(drivePullIdx in 0 until calRemindersIdx, "Drive pull must finish before Calendar task reminders: $trace")
        assertTrue(calRemindersIdx < tasksListIdx, "Calendar sync must finish before Google Tasks sync: $trace")
        assertTrue(tasksListIdx < finalDriveUploadIdx, "Final Drive push must happen after Google Tasks saves mappings: $trace")
        assertEquals(1, driveUploads, "Only one final Drive upload should occur: $trace")
        assertTrue("cal:upsertReminder:☑ Tâche Drive" in trace, "Calendar reminders must see newly pulled Drive task")
        assertTrue("tasks:insert:Tâche Drive" in trace, "Google Tasks must push newly pulled Drive task")
        assertEquals(1, convergedCalls)
    }

    @Test
    fun skipsRemoteTaskAndShadowReminderMutationsWhenDrivePullIsHeld() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val driveAuth = FakeDriveAuth()
        val calAuth = FakeCalAuth()
        val syncLog = AgendaSyncLog(clock = testClock)
        val driveSync = AgendaDriveSyncService(
            auth = driveAuth,
            drive = DriveClient(HttpClient(MockEngine { respond("", HttpStatusCode.InternalServerError) }), driveAuth),
            database = db,
            clock = testClock,
            isHeld = { true }, // AppLock holding Drive sync!
            syncLog = syncLog,
        )

        var reminderDeleted = false
        var tasksListed = false
        val calApi = object : CalendarApiClient {
            override suspend fun listCalendars(accountEmail: String) =
                listOf(GoogleCalendarInfo(id = "perso@example.com", summary = "Perso", primary = true, writable = true))
            override suspend fun listEvents(accountEmail: String, calendarId: String, timeMinMs: Long, timeMaxMs: Long, syncToken: String?) =
                CalendarEventsPage(emptyList(), nextSyncToken = "tok-1")
            override suspend fun upsertEvent(accountEmail: String, calendarId: String, existingEventId: String?, draft: GoogleCalendarEventDraft) =
                GoogleCalendarEvent(id = "ev", calendarId = calendarId, title = draft.title, startEpochMs = 0L, endEpochMs = 1L, allDay = true)
            override suspend fun deleteEvent(accountEmail: String, calendarId: String, eventId: String) {
                reminderDeleted = true
            }
            override suspend fun listTaskReminderEvents(accountEmail: String, calendarId: String) =
                listOf(GoogleCalendarTaskReminderEvent("ev-other-device", calendarId, "task:from-other-device", "☑ Autre appareil", "2026-12-20"))
        }
        val calSync = AgendaCalendarSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = calApi,
            agendaDao = db.agendaDao(),
            preferences = AgendaPreferences(InMemoryDeviceSettings()),
            clock = testClock,
            syncLog = syncLog,
        )
        val tasksApi = object : GoogleTasksApiClient {
            override suspend fun listTasks(accountEmail: String, taskListId: String): List<GoogleTaskItem> {
                tasksListed = true
                return emptyList()
            }
            override suspend fun insertTask(accountEmail: String, draft: GoogleTaskDraft, taskListId: String) =
                GoogleTaskItem(id = "gt", title = draft.title)
            override suspend fun patchTask(accountEmail: String, googleTaskId: String, draft: GoogleTaskDraft, taskListId: String) =
                GoogleTaskItem(id = googleTaskId, title = draft.title)
            override suspend fun deleteTask(accountEmail: String, googleTaskId: String, taskListId: String) {}
        }
        val tasksSync = AgendaGoogleTasksSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = tasksApi,
            agendaDao = db.agendaDao(),
            clock = testClock,
            syncLog = syncLog,
        )

        val coordinator = AgendaSyncCoordinator(
            driveSync = driveSync,
            calendarSync = calSync,
            tasksSync = tasksSync,
            spaceDao = db.spaceDao(),
            scope = scope,
            clock = testClock,
            syncLog = syncLog,
        )

        coordinator.syncNow(listOf(space))

        assertFalse(reminderDeleted, "Must NEVER delete another device's shadow reminder when Drive pull was skipped")
        assertFalse(tasksListed, "Must NEVER reconcile Google Tasks on stale local DB when Drive pull was skipped")
        assertTrue(syncLog.recentEntries().any { it.phase == AgendaSyncPhase.COORDINATOR && it.outcome == AgendaSyncOutcomeKind.SKIP })
    }
}
