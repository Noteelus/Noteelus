package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
        localUpdatedCount = 0
        val clock = testClock()
        syncService = AgendaGoogleTasksSyncService(
            calendarAuth = calAuth,
            driveAuth = driveAuth,
            api = fakeApi,
            agendaDao = db.agendaDao(),
            clock = clock,
            onLocalUpdated = { localUpdatedCount++ },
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
        db.close()
    }

    @Test
    fun pushesTopLevelTaskAndDatedSubtaskWithStableIdTagsAndDeletesWhenUnscheduled() = runTest {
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
        assertEquals("task:$taskUuid", extractNoteelusLocalKey(pushedParent.notes))

        val pushedSub = fakeApi.remoteById.values.first { it.title == "Photos d'identité" }
        assertEquals("2026-12-16", pushedSub.dueIso)
        assertEquals("sub:$taskUuid:$subId", extractNoteelusLocalKey(pushedSub.notes))
        assertTrue(pushedSub.notes?.startsWith("Carte d'identité\n") == true)

        // Unscheduling the subtask deletes only the subtask's Google Task
        nowMs += 5_000L
        repo.setTaskSubtaskDueDate(taskUuid, subId, null)
        syncService.syncForSpaces(listOf(space))

        assertTrue(fakeApi.remoteById[pushedSub.id]?.deleted == true)
        assertFalse(fakeApi.remoteById[pushedParent.id]?.deleted == true)
    }

    @Test
    fun pullsRemoteUpdatesAndImportsNewUntaggedGoogleTasksWithPreservedUserNotes() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val taskUuid = repo.addBoardTask(spaceId, "Appeler plombier", dueDateIso = "2026-12-16")
        syncService.syncForSpaces(listOf(space))
        val mapped = db.agendaDao().googleTaskSyncsForAccount("perso@example.com").single()

        // Remote user marks it done, edits title/due, and creates another Google Task with custom notes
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
            notes = "Poste rue Royale",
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
        val importedTask = imported.single()
        assertEquals("Acheter timbres", importedTask.title)
        assertEquals("2026-12-18", importedTask.dueDateIso)
        assertEquals(AgendaBoardStatus.TODO.wire, importedTask.boardStatus)
        assertTrue(localUpdatedCount > 0)

        // Imported remote task was stamped with [noteelus:task:<uuid>] while preserving user notes
        val taggedRemote = fakeApi.remoteById["gtask-remote-99"]!!
        assertEquals("task:${importedTask.uuid}", extractNoteelusLocalKey(taggedRemote.notes))
        assertTrue(taggedRemote.notes!!.startsWith("Poste rue Royale\n"))

        // Second sync creates zero duplicates
        syncService.syncForSpaces(listOf(space))
        assertEquals(2, db.agendaDao().allActiveTasksForSpace(spaceId).size)
    }

    @Test
    fun missingTasksScopeMarksNeedsReconnectWithoutFailing() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!
        fakeApi.throwScopeMissing = true

        syncService.syncForSpaces(listOf(space))

        assertTrue("perso@example.com" in syncService.needsReconnectEmails.value)
        assertEquals(AgendaGoogleTasksSyncStatus.NeedsReconnect, syncService.syncState.value)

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
    fun deduplicatesConcurrentTaggedRemoteCopiesByCanonicalSmallestId() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val waitUuid = repo.addBoardTask(
            spaceId,
            "Vérifier validation Google OAuth",
            status = AgendaBoardStatus.WAITING,
            dueDateIso = "2026-12-17",
        )
        val tagNotes = formatNoteelusGoogleTaskNotes("task:$waitUuid")

        // Two devices concurrently pushed the same Noteelus task ID -> both carry [noteelus:task:<waitUuid>]
        fakeApi.remoteById["gt-wait-2"] = GoogleTaskItem(
            id = "gt-wait-2",
            title = "Vérifier validation Google OAuth",
            notes = tagNotes,
            dueIso = "2026-12-17",
            updatedMs = nowMs - 1_000L,
        )
        fakeApi.remoteById["gt-wait-1"] = GoogleTaskItem(
            id = "gt-wait-1",
            title = "Vérifier validation Google OAuth",
            notes = tagNotes,
            dueIso = "2026-12-17",
            updatedMs = nowMs - 2_000L,
        )

        syncService.syncForSpaces(listOf(space))

        assertEquals(listOf(waitUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid })
        assertEquals(AgendaBoardStatus.WAITING.wire, db.agendaDao().taskByUuid(waitUuid)?.boardStatus)
        val activeRemote = fakeApi.remoteById.values.filter { !it.deleted }
        assertEquals(listOf("gt-wait-1"), activeRemote.map { it.id })

        // Second sync is idempotent
        syncService.syncForSpaces(listOf(space))
        assertEquals(listOf(waitUuid), db.agendaDao().allActiveTasksForSpace(spaceId).map { it.uuid })
        assertEquals(1, fakeApi.remoteById.values.count { !it.deleted })
    }

    @Test
    fun rebindsOnExactTagAndProtectsRichTasksAndNewerLocalEdits() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        val richUuid = repo.addBoardTask(spaceId, "Carte d'identité renouvellement")
        repo.addTaskSubtask(richUuid, "Pré-inscription")
        val waitUuid = repo.addBoardTask(
            spaceId,
            "Vérifier OAuth",
            status = AgendaBoardStatus.WAITING,
            dueDateIso = "2026-12-17",
        )
        val editedLocallyUuid = repo.addBoardTask(spaceId, "Éditée localement", dueDateIso = "2026-12-18")
        val bareDeletedUuid = repo.addBoardTask(spaceId, "Supprimée sur Google", dueDateIso = "2026-12-19")

        syncService.syncForSpaces(listOf(space))
        val mappingsBefore = db.agendaDao().googleTaskSyncsForAccount("perso@example.com").associateBy { it.localKey }

        nowMs += 5_000L
        val remoteDeleteTime = nowMs
        fakeApi.remoteById[mappingsBefore["task:$richUuid"]!!.googleTaskId] =
            fakeApi.remoteById[mappingsBefore["task:$richUuid"]!!.googleTaskId]!!.copy(deleted = true, updatedMs = remoteDeleteTime)
        fakeApi.remoteById[mappingsBefore["task:$waitUuid"]!!.googleTaskId] =
            fakeApi.remoteById[mappingsBefore["task:$waitUuid"]!!.googleTaskId]!!.copy(deleted = true, updatedMs = remoteDeleteTime)
        fakeApi.remoteById["gt-wait-survivor"] = GoogleTaskItem(
            id = "gt-wait-survivor",
            title = "Vérifier OAuth",
            notes = formatNoteelusGoogleTaskNotes("task:$waitUuid"),
            dueIso = "2026-12-17",
            updatedMs = remoteDeleteTime,
        )
        fakeApi.remoteById[mappingsBefore["task:$editedLocallyUuid"]!!.googleTaskId] =
            fakeApi.remoteById[mappingsBefore["task:$editedLocallyUuid"]!!.googleTaskId]!!.copy(deleted = true, updatedMs = remoteDeleteTime)
        fakeApi.remoteById[mappingsBefore["task:$bareDeletedUuid"]!!.googleTaskId] =
            fakeApi.remoteById[mappingsBefore["task:$bareDeletedUuid"]!!.googleTaskId]!!.copy(deleted = true, updatedMs = remoteDeleteTime)

        // Local edit strictly newer than remoteDeleteTime must win
        nowMs += 2_000L
        repo.updateTaskTitle(editedLocallyUuid, "Éditée localement (gardée)")

        syncService.syncForSpaces(listOf(space))

        assertNull(db.agendaDao().taskByUuid(richUuid)?.deletedAt, "Rich task with subtasks must never be deleted by Google Tasks")
        assertEquals(listOf("Pré-inscription"), AgendaSubtaskCodec.decode(db.agendaDao().taskByUuid(richUuid)?.subtasksJson).map { it.title })

        assertNull(db.agendaDao().taskByUuid(waitUuid)?.deletedAt)
        assertEquals(AgendaBoardStatus.WAITING.wire, db.agendaDao().taskByUuid(waitUuid)?.boardStatus)
        assertEquals("gt-wait-survivor", db.agendaDao().googleTaskSyncsForAccount("perso@example.com").single { it.localKey == "task:$waitUuid" }.googleTaskId)

        assertNull(db.agendaDao().taskByUuid(editedLocallyUuid)?.deletedAt, "Newer local edit must survive older remote delete")
        assertTrue(db.agendaDao().taskByUuid(bareDeletedUuid)?.deletedAt != null, "Bare task confirmed deleted remotely should be soft-deleted")
    }

    @Test
    fun zeroTitleHeuristicsNeverDeleteUntaggedGoogleTasksOrSiblingTasks() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space = db.spaceDao().spaceById(spaceId)!!

        // Local task with a subtask "Envoyer mail" + an undated task "Courses" + a tombstone "Relancer client"
        val parentUuid = repo.addBoardTask(spaceId, "Dossier banque")
        repo.addTaskSubtask(parentUuid, "Envoyer mail")
        val undatedCoursesUuid = repo.addBoardTask(spaceId, "Courses")
        val deletedUuid = repo.addBoardTask(spaceId, "Relancer client")
        repo.deleteTask(deletedUuid)

        // User creates genuine untagged Google Tasks with the EXACT same titles!
        fakeApi.remoteById["gt-user-mail"] = GoogleTaskItem(
            id = "gt-user-mail",
            title = "Envoyer mail",
            dueIso = "2026-12-20",
            updatedMs = nowMs - 1_000L,
        )
        fakeApi.remoteById["gt-user-courses"] = GoogleTaskItem(
            id = "gt-user-courses",
            title = "Courses",
            dueIso = "2026-12-21",
            updatedMs = nowMs - 1_000L,
        )
        fakeApi.remoteById["gt-user-relancer"] = GoogleTaskItem(
            id = "gt-user-relancer",
            title = "Relancer client",
            dueIso = "2026-12-22",
            updatedMs = nowMs - 5_000L,
        )

        // Meanwhile, a tagged remote copy of the deleted Noteelus task MUST be cleaned up,
        // and a tagged remote from another device whose Drive sync hasn't arrived yet MUST be skipped safely.
        fakeApi.remoteById["gt-stale-deleted-tagged"] = GoogleTaskItem(
            id = "gt-stale-deleted-tagged",
            title = "Relancer client",
            notes = formatNoteelusGoogleTaskNotes("task:$deletedUuid"),
            updatedMs = nowMs - 5_000L,
        )
        fakeApi.remoteById["gt-other-device-pending-drive"] = GoogleTaskItem(
            id = "gt-other-device-pending-drive",
            title = "Tâche créée sur Mac",
            notes = formatNoteelusGoogleTaskNotes("task:unseen-uuid-from-mac"),
            updatedMs = nowMs - 1_000L,
        )

        syncService.syncForSpaces(listOf(space))

        val activeLocal = db.agendaDao().allActiveTasksForSpace(spaceId)
        val activeTitles = activeLocal.map { it.title }
        assertTrue("Dossier banque" in activeTitles)
        assertTrue("Courses" in activeTitles)
        assertEquals(2, activeTitles.count { it == "Courses" }, "Dated Google Task 'Courses' must import alongside undated local 'Courses'")
        assertTrue("Envoyer mail" in activeTitles, "Untagged Google Task matching a subtask title must NEVER be deleted")
        assertTrue("Relancer client" in activeTitles, "Untagged Google Task matching a tombstone title must import cleanly")
        assertFalse("Tâche créée sur Mac" in activeTitles, "Unseen Noteelus-tagged task from another device must wait for Drive")

        assertTrue(fakeApi.remoteById["gt-stale-deleted-tagged"]?.deleted == true, "Tagged copy of tombstoned task must be deleted remotely")
        assertFalse(fakeApi.remoteById["gt-other-device-pending-drive"]?.deleted == true, "Unseen Noteelus-tagged task must NOT be deleted remotely")
        assertFalse(fakeApi.remoteById["gt-user-mail"]?.deleted == true)
        assertFalse(fakeApi.remoteById["gt-user-courses"]?.deleted == true)
        assertFalse(fakeApi.remoteById["gt-user-relancer"]?.deleted == true)
        assertNull(db.agendaDao().taskByUuid(undatedCoursesUuid)?.deletedAt)
    }
}
