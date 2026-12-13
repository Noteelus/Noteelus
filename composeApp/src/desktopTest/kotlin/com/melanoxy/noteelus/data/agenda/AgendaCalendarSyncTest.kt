package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
        val syncedAccounts = mutableListOf<String>()
        val lastDraftById = linkedMapOf<String, GoogleCalendarEventDraft>()
        var nextId = 1

        override suspend fun listCalendars(accountEmail: String): List<GoogleCalendarInfo> {
            if (offline) throw DriveException.Offline()
            return listOf(GoogleCalendarInfo("primary", "Principal", primary = true, colorHex = "#ff876f", writable = true))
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
            val accountEvents = if (accountEmail == "work@example.com") {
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
            } else {
                remoteEvents.values.toList()
            }
            return CalendarEventsPage(accountEvents, nextSyncToken = "sync-2")
        }

        override suspend fun upsertEvent(
            accountEmail: String,
            calendarId: String,
            existingEventId: String?,
            draft: GoogleCalendarEventDraft,
        ): GoogleCalendarEvent {
            if (offline) throw DriveException.Offline()
            val id = existingEventId ?: "gcal-${nextId++}"
            lastDraftById[id] = draft
            val d = AgendaDate.parse(draft.dateIso)!!
            val ev = GoogleCalendarEvent(
                id = id,
                calendarId = calendarId,
                title = draft.title,
                startEpochMs = d.toLocalEpochMillis(draft.startHour, draft.startMinute),
                endEpochMs = d.toLocalEpochMillis(draft.endHour, draft.endMinute),
                allDay = draft.allDay,
                recurrenceRule = draft.recurrence.rrule,
            )
            remoteEvents[id] = ev
            return ev
        }

        override suspend fun deleteEvent(accountEmail: String, calendarId: String, eventId: String) {
            if (offline) throw DriveException.Offline()
            remoteEvents.remove(eventId)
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
        val localId = syncService.createOrUpdateEvent(
            space = space,
            existingEvent = null,
            draft = GoogleCalendarEventDraft("Dentiste", targetDate.toIso(), 15, 0, 16, 0),
        )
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

        val createdId = syncService.createOrUpdateEvent(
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
        assertEquals(AgendaEventRecurrence.Weekly, fakeApi.lastDraftById[createdId]?.recurrence)
        assertEquals("RRULE:FREQ=WEEKLY", db.agendaDao().calendarEventByKey("work@example.com", "primary", createdId)?.recurrenceRule)
    }
}
