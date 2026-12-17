package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.assertFailsWith
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class AgendaGoogleTasksSyncTest {

    private lateinit var db: NoteeDatabase
    private lateinit var calAuth: FakeCalendarAuth
    private lateinit var driveAuth: FakeDriveAuth
    private lateinit var fakeApi: FakeGoogleTasksApi
    private lateinit var serviceScope: CoroutineScope
    private lateinit var syncService: AgendaGoogleTasksSyncService
    private lateinit var repo: AgendaRepository
    private var nowMs = 1_797_343_800_000L // 2026-12-15
    private var localUpdatedCount = 0

    private class FakeCalendarAuth : CalendarAuth {
        private val map = MutableStateFlow<Map<String, CalendarAccountState>>(
            mapOf("perso@example.com" to CalendarAccountState.Connected("perso@example.com"))
        )
        override val accounts: StateFlow<Map<String, CalendarAccountState>> = map.asStateFlow()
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

    private inner class FakeGoogleTasksApi : GoogleTasksApiClient {
        val remoteById = linkedMapOf<String, GoogleTaskItem>()
        var nextId = 1
        var throwScopeMissing = false

        override suspend fun listTasks(accountEmail: String, taskListId: String): List<GoogleTaskItem> {
            if (throwScopeMissing) throw TasksScopeMissingException()
            return remoteById.values.toList()
        }

        override suspend fun insertTask(
            accountEmail: String,
            draft: GoogleTaskDraft,
            taskListId: String,
        ): GoogleTaskItem {
            if (throwScopeMissing) throw TasksScopeMissingException()
            val id = "gtask-${nextId++}"
            nowMs += 1_000L
            val item = GoogleTaskItem(
                id = id,
                title = draft.title,
                notes = draft.notes,
                dueIso = draft.dueIso,
                completed = draft.completed,
                updatedMs = nowMs,
            )
            remoteById[id] = item
            return item
        }

        override suspend fun patchTask(
            accountEmail: String,
            googleTaskId: String,
            draft: GoogleTaskDraft,
            taskListId: String,
        ): GoogleTaskItem {
            if (throwScopeMissing) throw TasksScopeMissingException()
            nowMs += 1_000L
            val item = GoogleTaskItem(
                id = googleTaskId,
                title = draft.title,
                notes = draft.notes,
                dueIso = draft.dueIso,
                completed = draft.completed,
                updatedMs = nowMs,
            )
            remoteById[googleTaskId] = item
            return item
        }

        override suspend fun deleteTask(accountEmail: String, googleTaskId: String, taskListId: String) {
            if (throwScopeMissing) throw TasksScopeMissingException()
            remoteById[googleTaskId]?.let {
                remoteById[googleTaskId] = it.copy(deleted = true, updatedMs = nowMs + 1_000L)
            }
        }
    }

    private fun testClock() = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
    }

    @BeforeTest
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder<NoteeDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        calAuth = FakeCalendarAuth()
        driveAuth = FakeDriveAuth()
        fakeApi = FakeGoogleTasksApi()
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        localUpdatedCount = 0
        val clock = testClock()
        syncService = AgendaGoogleTasksSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = fakeApi,
            agendaDao = db.agendaDao(),
            spaceDao = db.spaceDao(),
            scope = serviceScope,
            clock = clock,
            onLocalUpdated = { localUpdatedCount++ },
            debounceMillis = 10L,
        )
        repo = AgendaRepository(
            agendaDao = db.agendaDao(),
            noteDao = db.noteDao(),
            folderDao = db.folderDao(),
            containerDao = db.containerDao(),
            clock = clock,
        )
    }

    @AfterTest
    fun tearDown() {
        serviceScope.cancel()
        db.close()
    }

    @Test
    fun pushesTopLevelTaskAndDatedSubtaskAndDeletesRemoteWhenUnscheduled() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val taskUuid = repo.addBoardTask(spaceId, "Carte d'identité", dueDateIso = "2026-12-20")
        val subId = repo.addTaskSubtask(taskUuid, "Photos d'identité")
        repo.setTaskSubtaskDueDate(taskUuid, subId, "2026-12-16")

        nowMs += 500L
        syncService.syncForSpaces(listOf(space))

        assertEquals(2, fakeApi.remoteById.size)
        val pushedParent = fakeApi.remoteById.values.first { it.title == "Carte d'identité" }
        assertEquals("2026-12-20", pushedParent.dueIso)
        assertNull(pushedParent.notes)

        val pushedSub = fakeApi.remoteById.values.first { it.title == "Photos d'identité" }
        assertEquals("2026-12-16", pushedSub.dueIso)
        assertEquals("Carte d'identité", pushedSub.notes)

        // Unscheduling the subtask deletes only the subtask's Google Task
        nowMs += 5_000L
        repo.setTaskSubtaskDueDate(taskUuid, subId, null)
        syncService.syncForSpaces(listOf(space))

        assertTrue(fakeApi.remoteById[pushedSub.id]?.deleted == true)
        assertFalse(fakeApi.remoteById[pushedParent.id]?.deleted == true)
    }

    @Test
    fun pullsRemoteUpdatesAndImportsNewGoogleTasksWithoutDuplication() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val taskUuid = repo.addBoardTask(spaceId, "Appeler plombier", dueDateIso = "2026-12-16")
        syncService.syncForSpaces(listOf(space))
        val mapped = db.agendaDao().googleTaskSyncsForAccount("perso@example.com").single()

        // Remote user marks it done, edits title/due, and creates another Google Task
        nowMs += 5_000L
        fakeApi.remoteById[mapped.googleTaskId] = fakeApi.remoteById[mapped.googleTaskId]!!.copy(
            title = "Plombier OK",
            dueIso = "2026-12-17",
            completed = true,
            updatedMs = nowMs,
        )
        fakeApi.remoteById["gtask-remote-99"] = GoogleTaskItem(
            id = "gtask-remote-99",
            title = "Acheter timbres",
            dueIso = "2026-12-18",
            completed = false,
            updatedMs = nowMs,
        )

        syncService.syncForSpaces(listOf(space))

        val updatedLocal = db.agendaDao().taskByUuid(taskUuid)!!
        assertEquals("Plombier OK", updatedLocal.title)
        assertEquals("2026-12-17", updatedLocal.dueDateIso)
        assertTrue(updatedLocal.done)
        assertEquals(AgendaBoardStatus.DONE.wire, updatedLocal.boardStatus)

        val imported = db.agendaDao().allTasksForSpace(spaceId).filter { it.deletedAt == null && it.uuid != taskUuid }
        assertEquals(1, imported.size)
        assertEquals("Acheter timbres", imported.single().title)
        assertEquals("2026-12-18", imported.single().dueDateIso)
        assertTrue(localUpdatedCount > 0)

        // Second sync creates zero duplicates
        syncService.syncForSpaces(listOf(space))
        val allActive = db.agendaDao().allTasksForSpace(spaceId).filter { it.deletedAt == null }
        assertEquals(2, allActive.size)
    }

    @Test
    fun missingTasksScopeMarksNeedsReconnectWithoutFailing() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        fakeApi.throwScopeMissing = true

        syncService.syncForSpaces(listOf(space))

        assertTrue("perso@example.com" in syncService.needsReconnectEmails.value)
        assertEquals(AgendaGoogleTasksSyncStatus.NeedsReconnect, syncService.syncState.value)

        // Reconnect clears flag on next sync
        fakeApi.throwScopeMissing = false
        syncService.syncForSpaces(listOf(space))
        assertTrue(syncService.needsReconnectEmails.value.isEmpty())
        assertTrue(syncService.syncState.value is AgendaGoogleTasksSyncStatus.Synced)
    }

    @Test
    fun http403DistinguishesMissingScopeFromDisabledApi() = runTest {
        val disabledClient = GoogleTasksClient(
            http = HttpClient(MockEngine {
                respond(
                    content = """{"error":{"code":403,"message":"Google Tasks API has not been used in project 242726323767 before or it is disabled.","errors":[{"reason":"accessNotConfigured"}]}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }),
            auth = calAuth,
        )
        val disabledErr = assertFailsWith<DriveException.Http> {
            disabledClient.listTasks("perso@example.com")
        }
        assertEquals(403, disabledErr.status)
        assertTrue(disabledErr.reason?.contains("accessNotConfigured") == true)

        val scopeClient = GoogleTasksClient(
            http = HttpClient(MockEngine {
                respond(
                    content = """{"error":{"code":403,"message":"Request had insufficient authentication scopes.","errors":[{"reason":"insufficientPermissions"}]}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }),
            auth = calAuth,
        )
        assertFailsWith<TasksScopeMissingException> {
            scopeClient.listTasks("perso@example.com")
        }
    }

    @Test
    fun deduplicatesRemoteGoogleTasksUsingCanonicalSmallestId() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val parentUuid = repo.addBoardTask(spaceId, "Carte d'identité renouvellement", dueDateIso = null)
        val subId = repo.addTaskSubtask(parentUuid, "Photos d'identité")
        repo.setTaskSubtaskDueDate(parentUuid, subId, "2026-12-16")
        val waitUuid = repo.addBoardTask(
            spaceId,
            "Vérifier validation Branding Google OAuth",
            status = AgendaBoardStatus.WAITING,
            dueDateIso = "2026-12-17",
        )

        // Remote Google Tasks contains 2 duplicate entries for both items
        fakeApi.remoteById["gt-sub-2"] = GoogleTaskItem(
            id = "gt-sub-2",
            title = "Photos d'identité",
            notes = null,
            dueIso = "2026-12-16",
            updatedMs = nowMs - 1_000L,
        )
        fakeApi.remoteById["gt-sub-1"] = GoogleTaskItem(
            id = "gt-sub-1",
            title = "Photos d'identité",
            notes = "Carte d'identité renouvellement",
            dueIso = "2026-12-16",
            updatedMs = nowMs - 2_000L,
        )
        fakeApi.remoteById["gt-wait-2"] = GoogleTaskItem(
            id = "gt-wait-2",
            title = "Vérifier validation Branding Google OAuth",
            notes = null,
            dueIso = "2026-12-17",
            updatedMs = nowMs - 1_000L,
        )
        fakeApi.remoteById["gt-wait-1"] = GoogleTaskItem(
            id = "gt-wait-1",
            title = "Vérifier validation Branding Google OAuth",
            notes = null,
            dueIso = "2026-12-17",
            updatedMs = nowMs - 2_000L,
        )

        syncService.syncForSpaces(listOf(space))

        val activeLocalTasks = db.agendaDao().allActiveTasksForSpace(spaceId)
        assertEquals(setOf(parentUuid, waitUuid), activeLocalTasks.map { it.uuid }.toSet())
        assertEquals(AgendaBoardStatus.WAITING.wire, db.agendaDao().taskByUuid(waitUuid)?.boardStatus)

        val activeRemote = fakeApi.remoteById.values.filter { !it.deleted }
        assertEquals(listOf("gt-sub-1"), activeRemote.filter { it.title == "Photos d'identité" }.map { it.id })
        assertEquals(listOf("gt-wait-1"), activeRemote.filter { it.title == "Vérifier validation Branding Google OAuth" }.map { it.id })
        assertEquals(1, activeRemote.count { it.title == "Carte d'identité renouvellement" })

        // Second sync remains idempotent with zero duplicates
        syncService.syncForSpaces(listOf(space))
        assertEquals(setOf(parentUuid, waitUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid }.toSet())
        assertEquals(3, fakeApi.remoteById.values.count { !it.deleted })
    }

    @Test
    fun rebindsWhenMappedRemoteDeletedWhileDuplicateSurvivesAndProtectsRichTasks() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val richUuid = repo.addBoardTask(spaceId, "Carte d'identité renouvellement", dueDateIso = null)
        val sub1 = repo.addTaskSubtask(richUuid, "Pré-inscription")
        repo.toggleTaskSubtask(richUuid, sub1)
        val sub2 = repo.addTaskSubtask(richUuid, "Photos d'identité")
        repo.setTaskSubtaskDueDate(richUuid, sub2, "2026-12-16")
        val waitUuid = repo.addBoardTask(
            spaceId,
            "Vérifier validation Branding Google OAuth",
            status = AgendaBoardStatus.WAITING,
            dueDateIso = "2026-12-17",
        )
        val bareUuid = repo.addBoardTask(spaceId, "Acheter timbres", dueDateIso = "2026-12-18")

        syncService.syncForSpaces(listOf(space))
        val mappingsBefore = db.agendaDao().googleTaskSyncsForAccount("perso@example.com").associateBy { it.localKey }
        val richRemoteId = mappingsBefore["task:$richUuid"]!!.googleTaskId
        val waitRemoteId = mappingsBefore["task:$waitUuid"]!!.googleTaskId
        val bareRemoteId = mappingsBefore["task:$bareUuid"]!!.googleTaskId

        // Simulate remote deletions:
        // - richUuid's Google Task is deleted with NO duplicate -> must NEVER destroy the rich task or its subtasks!
        // - waitUuid's mapped Google Task is deleted while a duplicate remote copy survives -> must rebind and preserve WAITING!
        // - bareUuid's Google Task is deleted with NO duplicate -> soft-deleted normally
        nowMs += 5_000L
        fakeApi.remoteById[richRemoteId] = fakeApi.remoteById[richRemoteId]!!.copy(deleted = true, updatedMs = nowMs)
        fakeApi.remoteById[waitRemoteId] = fakeApi.remoteById[waitRemoteId]!!.copy(deleted = true, updatedMs = nowMs)
        fakeApi.remoteById["gt-wait-survivor"] = GoogleTaskItem(
            id = "gt-wait-survivor",
            title = "Vérifier validation Branding Google OAuth",
            dueIso = "2026-12-17",
            updatedMs = nowMs,
        )
        fakeApi.remoteById[bareRemoteId] = fakeApi.remoteById[bareRemoteId]!!.copy(deleted = true, updatedMs = nowMs)

        syncService.syncForSpaces(listOf(space))

        val richAfter = db.agendaDao().taskByUuid(richUuid)!!
        assertNull(richAfter.deletedAt, "Rich task with subtasks must never be soft-deleted by Google Tasks")
        val subtasksAfter = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.decode(richAfter.subtasksJson)
        assertEquals(listOf("Pré-inscription", "Photos d'identité"), subtasksAfter.map { it.title })

        val waitAfter = db.agendaDao().taskByUuid(waitUuid)!!
        assertNull(waitAfter.deletedAt, "Task with surviving remote duplicate must be rebound, not deleted")
        assertEquals(AgendaBoardStatus.WAITING.wire, waitAfter.boardStatus)
        val waitMappingAfter = db.agendaDao().googleTaskSyncsForAccount("perso@example.com")
            .single { it.localKey == "task:$waitUuid" }
        assertEquals("gt-wait-survivor", waitMappingAfter.googleTaskId)

        assertTrue(db.agendaDao().taskByUuid(bareUuid)?.deletedAt != null, "Bare task deleted remotely with no survivor should be soft-deleted")
        assertEquals(setOf(richUuid, waitUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid }.toSet())
    }

    @Test
    fun phase2RebindsToSmallerCanonicalIdAndDeletesLargerMappedDuplicate() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val taskUuid = repo.addBoardTask(spaceId, "Vérifier OAuth", status = AgendaBoardStatus.WAITING, dueDateIso = "2026-12-17")
        syncService.syncForSpaces(listOf(space))

        val mappedBefore = db.agendaDao().googleTaskSyncsForAccount("perso@example.com").single()
        val largerId = mappedBefore.googleTaskId // e.g. "gtask-1"
        val smallerId = "aa-canonical-1" // lexicographically smaller than "gtask-1"
        fakeApi.remoteById[smallerId] = GoogleTaskItem(
            id = smallerId,
            title = "Vérifier OAuth",
            dueIso = "2026-12-17",
            updatedMs = nowMs,
        )

        syncService.syncForSpaces(listOf(space))

        val mappedAfter = db.agendaDao().googleTaskSyncsForAccount("perso@example.com").single()
        assertEquals(smallerId, mappedAfter.googleTaskId)
        assertTrue(fakeApi.remoteById[largerId]?.deleted == true)
        assertFalse(fakeApi.remoteById[smallerId]?.deleted == true)
        assertEquals(AgendaBoardStatus.WAITING.wire, db.agendaDao().taskByUuid(taskUuid)?.boardStatus)
        assertEquals(listOf(taskUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid })
    }

    @Test
    fun subtaskWithDriftedDateMatchesByParentNotesWithoutDuplicating() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val parentUuid = repo.addBoardTask(spaceId, "Carte d'identité renouvellement", dueDateIso = null)
        val subId = repo.addTaskSubtask(parentUuid, "Photos d'identité")
        repo.setTaskSubtaskDueDate(parentUuid, subId, "2026-12-15")

        // Another device already pushed the same subtask with a newer date (2026-12-16) and parent title in notes
        fakeApi.remoteById["gt-other-device"] = GoogleTaskItem(
            id = "gt-other-device",
            title = "Photos d'identité",
            notes = "Carte d'identité renouvellement",
            dueIso = "2026-12-16",
            updatedMs = nowMs - 1_000L,
        )

        syncService.syncForSpaces(listOf(space))

        // Must match the existing remote subtask instead of importing a duplicate top-level task & inserting a 2nd remote
        val activeLocal = db.agendaDao().allActiveTasksForSpace(spaceId)
        assertEquals(listOf(parentUuid), activeLocal.map { it.uuid })
        val activeRemotePhotos = fakeApi.remoteById.values.filter { !it.deleted && it.title == "Photos d'identité" }
        assertEquals(1, activeRemotePhotos.size)
        assertEquals("gt-other-device", activeRemotePhotos.single().id)
    }

    @Test
    fun cleansUpLocalBareDuplicatesPhantomSubtasksAndUnmappedDeletedRemotes() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        // 2 legitimate rich tasks
        val oauthUuid = repo.addBoardTask(
            spaceId,
            "Finaliser la validation Google OAuth",
            dueDateIso = "2026-12-17",
            linkedNoteUuid = "note-oauth",
        )
        repo.addTaskSubtask(oauthUuid, "Filmer la vidéo démo OAuth")

        val idCardUuid = repo.addBoardTask(
            spaceId,
            "Carte d'identité renouvellement",
            dueDateIso = null,
            linkedNoteUuid = "note-id-card",
        )
        val subPre = repo.addTaskSubtask(idCardUuid, "Pré-inscription")
        repo.toggleTaskSubtask(idCardUuid, subPre)
        val subPhotos = repo.addTaskSubtask(idCardUuid, "Photos d'identité")
        repo.setTaskSubtaskDueDate(idCardUuid, subPhotos, "2026-12-16")

        // Pre-existing junk duplicates (matching the Android screenshot):
        val bareIdCardDup = repo.addBoardTask(spaceId, "Carte d'identité renouvellement", dueDateIso = null)
        val phantomPhotos1 = repo.addBoardTask(spaceId, "Photos d'identité", dueDateIso = null)
        val phantomPhotos2 = repo.addBoardTask(spaceId, "Photos d'identité", dueDateIso = "2026-12-16")

        // Tombstone for a task already deleted on Desktop
        val deletedOAuthUuid = repo.addBoardTask(spaceId, "Vérifier validation Branding Google OAuth", dueDateIso = null)
        val remoteOldTime = nowMs - 10_000L
        val tombstoneTime = nowMs - 5_000L
        db.agendaDao().upsertTask(
            db.agendaDao().taskByUuid(deletedOAuthUuid)!!.copy(deletedAt = tombstoneTime, updatedAt = tombstoneTime)
        )

        // Remote Google Tasks also has orphan duplicates, an undated subtask leftover, and an old deleted remote
        fakeApi.remoteById["gt-dup-idcard"] = GoogleTaskItem(id = "gt-dup-idcard", title = "Carte d'identité renouvellement", updatedMs = remoteOldTime)
        fakeApi.remoteById["gt-dup-photos-1"] = GoogleTaskItem(id = "gt-dup-photos-1", title = "Photos d'identité", dueIso = null, updatedMs = remoteOldTime)
        fakeApi.remoteById["gt-dup-photos-2"] = GoogleTaskItem(id = "gt-dup-photos-2", title = "Photos d'identité", dueIso = "2026-12-16", updatedMs = remoteOldTime)
        fakeApi.remoteById["gt-orphan-undated-sub"] = GoogleTaskItem(id = "gt-orphan-undated-sub", title = "Pré-inscription", dueIso = null, updatedMs = remoteOldTime)
        fakeApi.remoteById["gt-zombie-unmapped"] = GoogleTaskItem(id = "gt-zombie-unmapped", title = "Vérifier validation Branding Google OAuth", updatedMs = remoteOldTime)

        db.agendaDao().upsertGoogleTaskSyncs(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity(
                    accountEmail = "perso@example.com",
                    localKey = "task:$bareIdCardDup",
                    spaceId = spaceId,
                    taskUuid = bareIdCardDup,
                    googleTaskId = "gt-dup-idcard",
                    lastSyncedTitle = "Carte d'identité renouvellement",
                    lastSyncedRemoteUpdatedAt = remoteOldTime,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity(
                    accountEmail = "perso@example.com",
                    localKey = "task:$phantomPhotos1",
                    spaceId = spaceId,
                    taskUuid = phantomPhotos1,
                    googleTaskId = "gt-dup-photos-1",
                    lastSyncedTitle = "Photos d'identité",
                    lastSyncedRemoteUpdatedAt = remoteOldTime,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity(
                    accountEmail = "perso@example.com",
                    localKey = "task:$phantomPhotos2",
                    spaceId = spaceId,
                    taskUuid = phantomPhotos2,
                    googleTaskId = "gt-dup-photos-2",
                    lastSyncedTitle = "Photos d'identité",
                    lastSyncedDueIso = "2026-12-16",
                    lastSyncedRemoteUpdatedAt = remoteOldTime,
                ),
            )
        )

        syncService.syncForSpaces(listOf(space))

        // Only the 2 real rich tasks survive locally
        val activeLocal = db.agendaDao().allActiveTasksForSpace(spaceId)
        assertEquals(setOf(oauthUuid, idCardUuid), activeLocal.map { it.uuid }.toSet())

        // Remote Google Tasks converges cleanly to the 3 real items (2 tasks + 1 dated subtask)
        val activeRemote = fakeApi.remoteById.values.filter { !it.deleted }
        assertEquals(3, activeRemote.size)
        assertEquals(1, activeRemote.count { it.title == "Finaliser la validation Google OAuth" })
        assertEquals(1, activeRemote.count { it.title == "Carte d'identité renouvellement" })
        assertEquals(1, activeRemote.count { it.title == "Photos d'identité" && it.dueIso == "2026-12-16" })
        assertEquals(0, activeRemote.count { it.title == "Vérifier validation Branding Google OAuth" })
        assertEquals(0, activeRemote.count { it.title == "Pré-inscription" })

        // Second sync is completely idempotent
        syncService.syncForSpaces(listOf(space))
        assertEquals(setOf(oauthUuid, idCardUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid }.toSet())
        assertEquals(3, fakeApi.remoteById.values.count { !it.deleted })
    }

    @Test
    fun deduplicatingBareDuplicateNeverDeletesSurvivingOriginalOnSubsequentSyncs() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        // Original bare WAITING task + a bare TODO duplicate with the same title
        val originalUuid = repo.addBoardTask(
            spaceId,
            "Vérifier validation Branding Google OAuth",
            status = AgendaBoardStatus.WAITING,
            dueDateIso = "2026-12-17",
        )
        val duplicateUuid = repo.addBoardTask(
            spaceId,
            "Vérifier validation Branding Google OAuth",
            status = AgendaBoardStatus.TODO,
            dueDateIso = "2026-12-17",
        )

        // Sync #1 removes only the duplicate, creating a tombstone newer than originalUuid.updatedAt
        nowMs += 5_000L
        syncService.syncForSpaces(listOf(space))

        assertTrue(db.agendaDao().taskByUuid(duplicateUuid)?.deletedAt != null)
        assertNull(db.agendaDao().taskByUuid(originalUuid)?.deletedAt)
        assertEquals(AgendaBoardStatus.WAITING.wire, db.agendaDao().taskByUuid(originalUuid)?.boardStatus)

        // Sync #2 and #3 must NEVER delete the surviving bare original because of the duplicate's tombstone
        nowMs += 5_000L
        syncService.syncForSpaces(listOf(space))
        nowMs += 5_000L
        syncService.syncForSpaces(listOf(space))

        val surviving = db.agendaDao().taskByUuid(originalUuid)
        assertNull(surviving?.deletedAt, "Surviving bare task must never be deleted by a sibling tombstone")
        assertEquals(AgendaBoardStatus.WAITING.wire, surviving?.boardStatus)
        assertEquals(listOf(originalUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid })
        assertEquals(1, fakeApi.remoteById.values.count { !it.deleted && it.title == "Vérifier validation Branding Google OAuth" })
    }

    @Test
    fun sharedGoogleTaskIdSoftDeletesBareDuplicateInsteadOfRepushing() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val richUuid = repo.addBoardTask(spaceId, "Dossier banque", linkedNoteUuid = "note-1")
        val bareUuid = repo.addBoardTask(spaceId, "Dossier banque")

        fakeApi.remoteById["gt-shared"] = GoogleTaskItem(id = "gt-shared", title = "Dossier banque", updatedMs = nowMs)
        db.agendaDao().upsertGoogleTaskSyncs(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity(
                    accountEmail = "perso@example.com",
                    localKey = "task:$richUuid",
                    spaceId = spaceId,
                    taskUuid = richUuid,
                    googleTaskId = "gt-shared",
                    lastSyncedTitle = "Dossier banque",
                    lastSyncedRemoteUpdatedAt = nowMs,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity(
                    accountEmail = "perso@example.com",
                    localKey = "task:$bareUuid",
                    spaceId = spaceId,
                    taskUuid = bareUuid,
                    googleTaskId = "gt-shared",
                    lastSyncedTitle = "Dossier banque",
                    lastSyncedRemoteUpdatedAt = nowMs,
                ),
            )
        )

        syncService.syncForSpaces(listOf(space))

        assertEquals(listOf(richUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid })
        assertTrue(db.agendaDao().taskByUuid(bareUuid)?.deletedAt != null)
        assertEquals(listOf("gt-shared"), fakeApi.remoteById.values.filter { !it.deleted }.map { it.id })
    }

    @Test
    fun preservesDistinctDatedTasksWithSameTitle() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val firstUuid = repo.addBoardTask(spaceId, "Appeler maman", dueDateIso = "2026-12-16")
        val secondUuid = repo.addBoardTask(spaceId, "Appeler maman", dueDateIso = "2026-12-23")

        syncService.syncForSpaces(listOf(space))

        assertEquals(setOf(firstUuid, secondUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid }.toSet())
        assertEquals(2, fakeApi.remoteById.values.count { !it.deleted && it.title == "Appeler maman" })
    }

    @Test
    fun runsBeforeSyncHookBeforeQueryingGoogleTasks() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        val events = mutableListOf<String>()

        val trackingApi = object : GoogleTasksApiClient by fakeApi {
            override suspend fun listTasks(accountEmail: String, taskListId: String): List<GoogleTaskItem> {
                events += "listTasks"
                return fakeApi.listTasks(accountEmail, taskListId)
            }
        }
        val orderedService = AgendaGoogleTasksSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = trackingApi,
            agendaDao = db.agendaDao(),
            spaceDao = db.spaceDao(),
            scope = serviceScope,
            clock = testClock(),
            beforeSync = { events += "beforeSync" },
            debounceMillis = 10L,
        )

        orderedService.syncForSpaces(listOf(space))

        assertEquals(listOf("beforeSync", "listTasks"), events)
    }
}
