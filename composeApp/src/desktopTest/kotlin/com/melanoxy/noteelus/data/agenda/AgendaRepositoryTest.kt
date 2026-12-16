package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.database.MIGRATION_24_25
import com.melanoxy.noteelus.data.local.database.MIGRATION_25_26
import com.melanoxy.noteelus.data.local.database.MIGRATION_26_27
import com.melanoxy.noteelus.data.local.database.MIGRATION_27_28
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class AgendaRepositoryTest {

    private lateinit var db: NoteeDatabase
    private lateinit var repo: AgendaRepository
    private var fakeNow = 1_765_000_000_000L
    private val testClock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(fakeNow)
    }

    @BeforeTest
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder<NoteeDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        repo = AgendaRepository(
            agendaDao = db.agendaDao(),
            noteDao = db.noteDao(),
            folderDao = db.folderDao(),
            containerDao = db.containerDao(),
            clock = testClock,
            documentFileDao = db.documentFileDao(),
        )
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    @Test
    fun seedsDefaultsLazilyAndSupportsMagnetsRecurrenceAndTombstones() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        repo.ensureDefaultTemplates(spaceId)
        repo.ensureDefaultTemplates(spaceId) // idempotent

        val weekStart = AgendaDate(2026, 12, 7)
        val snap1 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        assertEquals(8, snap1.templates.size)

        // Create a recurring magnet for Mondays and Thursdays
        val mask = AgendaDate(2026, 12, 7).dayBit or AgendaDate(2026, 12, 10).dayBit
        val tmplUuid = repo.createMagnetTemplate(spaceId, "Escalade", "run", ContainerColor.Green, mask)

        repo.ensureRecurringMagnetsForWeek(spaceId, weekStart)
        val snap2 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        val mondayInst = snap2.magnetInstancesByDay["2026-12-07"].orEmpty().single()
        val thursdayInst = snap2.magnetInstancesByDay["2026-12-10"].orEmpty().single()
        assertEquals(tmplUuid, mondayInst.instance.templateUuid)
        assertEquals(tmplUuid, thursdayInst.instance.templateUuid)

        // Delete Thursday's occurrence: re-running ensureRecurringMagnetsForWeek must NOT resurrect it
        repo.deleteMagnetInstance(thursdayInst.instance.uuid)
        repo.ensureRecurringMagnetsForWeek(spaceId, weekStart)
        val snap3 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        assertEquals(0, snap3.magnetInstancesByDay["2026-12-10"].orEmpty().size)

        // Toggle done & edit detail on Monday
        repo.toggleMagnetDone(mondayInst.instance.uuid)
        repo.updateMagnetDetail(mondayInst.instance.uuid, "18h · Bloc")
        val snap4 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        val updated = snap4.magnetInstancesByDay["2026-12-07"]!!.single().instance
        assertTrue(updated.done)
        assertEquals("18h · Bloc", updated.detail)
    }

    @Test
    fun rolloverCarriesOpenTasksFromPreviousWeekAndProtectsKeychainNotes() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Work"))
        val normalContainer = db.containerDao().insertLast(ContainerEntity(name = "Projets", spaceId = spaceId))
        val keychainContainer = db.containerDao().insertLast(ContainerEntity(name = "Trousseau", spaceId = spaceId, isKeychain = true, isEncrypted = true))
        val normalFolder = db.folderDao().insertLast(FolderEntity(name = "Docs", containerId = normalContainer))
        val keychainFolder = db.folderDao().insertLast(FolderEntity(name = "Logins", containerId = keychainContainer))
        val normalNoteId = db.noteDao().insertLast(NoteEntity(folderId = normalFolder, title = "Sprint Q4", content = ""))
        val keychainNoteId = db.noteDao().insertLast(NoteEntity(folderId = keychainFolder, title = "Secret", content = ""))
        val normalNote = db.noteDao().getNoteById(normalNoteId).first()!!
        val keychainNote = db.noteDao().getNoteById(keychainNoteId).first()!!

        // Linkable notes exclude keychain
        val linkable = repo.observeLinkableNotes(listOf(spaceId)).first()
        assertEquals(listOf(normalNote.uuid), linkable.map { it.noteUuid })

        // Pin both (even if keychain somehow pinned, snapshot hides it as locked/missing)
        repo.pinNote(spaceId, normalNote.uuid)
        repo.pinNote(spaceId, keychainNote.uuid)

        val currentWeek = AgendaDate(2026, 12, 7)
        val prevWeek = currentWeek.minusDays(7)
        repo.addDayTask(spaceId, prevWeek.toIso(), "Rédiger bilan", priority = true)
        repo.addWeeklyTask(spaceId, prevWeek.isoWeekKey(), "Archiver docs")
        val doneTask = repo.addDayTask(spaceId, prevWeek.plusDays(1).toIso(), "Déjà fait")
        repo.toggleTaskDone(doneTask)

        val before = repo.observeWeekSnapshot(listOf(spaceId), spaceId, currentWeek).first()
        assertEquals(2, before.rolloverOpenTasks.size)
        assertFalse(before.rolloverDismissed)
        assertEquals("Sprint Q4", before.pinnedNotes.first { it.pinned.noteUuid == normalNote.uuid }.title)
        assertTrue(before.pinnedNotes.first { it.pinned.noteUuid == keychainNote.uuid }.isLockedOrMissing)

        val moved = repo.rolloverPreviousWeek(listOf(spaceId), currentWeek)
        assertEquals(2, moved)
        val after = repo.observeWeekSnapshot(listOf(spaceId), spaceId, currentWeek).first()
        assertEquals(0, after.rolloverOpenTasks.size)
        assertEquals(2, after.weeklyTasks.size)
    }

    @Test
    fun placedMagnetPersistsAcrossWeeksByDefaultUntilRemovedOrMadeOneShot() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        repo.ensureDefaultTemplates(spaceId)
        val tmplUuid = db.agendaDao().allTemplatesForSpace(spaceId).first().uuid

        val week1 = AgendaDate(2026, 12, 7)
        val week2 = AgendaDate(2026, 12, 14)
        val week3 = AgendaDate(2026, 12, 21)

        // Placing a magnet on Monday of week 1 enables weekly recurrence on Mondays by default
        val placedUuid = repo.placeMagnet(spaceId, tmplUuid, "2026-12-07")
        repo.ensureRecurringMagnetsForWeek(spaceId, week1)
        val snapW1 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week1).first()
        val w1Instances = snapW1.magnetInstancesByDay["2026-12-07"].orEmpty()
        assertEquals(1, w1Instances.size)
        assertEquals(placedUuid, w1Instances.single().instance.uuid)
        assertTrue(w1Instances.single().instance.recurrenceMask != 0)

        // Switching to week 2 carries it automatically onto next Monday
        repo.ensureRecurringMagnetsForWeek(spaceId, week2)
        val snapW2 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week2).first()
        assertEquals(1, snapW2.magnetInstancesByDay["2026-12-14"].orEmpty().size)

        // Turning off weekly recurrence makes it one-shot: stays in week 1, cleared in untouched week 2 & week 3
        repo.setMagnetWeeklyRecurrence(placedUuid, false)
        repo.ensureRecurringMagnetsForWeek(spaceId, week3)
        val snapW1OneShot = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week1).first()
        val snapW2OneShot = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week2).first()
        val snapW3OneShot = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week3).first()
        assertEquals(1, snapW1OneShot.magnetInstancesByDay["2026-12-07"].orEmpty().size)
        assertEquals(0, snapW1OneShot.magnetInstancesByDay["2026-12-07"]!!.single().instance.recurrenceMask)
        assertEquals(0, snapW2OneShot.magnetInstancesByDay["2026-12-14"].orEmpty().size)
        assertEquals(0, snapW3OneShot.magnetInstancesByDay["2026-12-21"].orEmpty().size)

        // Re-enabling recurrence (or deleting & placing again) restores week 2 persistence, and deleting removes current + untouched future weeks
        repo.setMagnetWeeklyRecurrence(placedUuid, true)
        repo.ensureRecurringMagnetsForWeek(spaceId, week2)
        val restored = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week2).first()
        assertEquals(1, restored.magnetInstancesByDay["2026-12-14"].orEmpty().size)

        val currentW1Uuid = repo.observeWeekSnapshot(listOf(spaceId), spaceId, week1).first()
            .magnetInstancesByDay["2026-12-07"]!!.single().instance.uuid
        repo.deleteMagnetInstance(currentW1Uuid)
        repo.ensureRecurringMagnetsForWeek(spaceId, week3)
        assertEquals(0, repo.observeWeekSnapshot(listOf(spaceId), spaceId, week1).first().magnetInstancesByDay["2026-12-07"].orEmpty().size)
        assertEquals(0, repo.observeWeekSnapshot(listOf(spaceId), spaceId, week2).first().magnetInstancesByDay["2026-12-14"].orEmpty().size)
        assertEquals(0, repo.observeWeekSnapshot(listOf(spaceId), spaceId, week3).first().magnetInstancesByDay["2026-12-21"].orEmpty().size)

        // Placing again on that Monday after deletion reuses the slot and persists across future weeks
        val rePlacedUuid = repo.placeMagnet(spaceId, tmplUuid, "2026-12-07")
        repo.ensureRecurringMagnetsForWeek(spaceId, week2)
        assertEquals(rePlacedUuid, repo.observeWeekSnapshot(listOf(spaceId), spaceId, week1).first().magnetInstancesByDay["2026-12-07"]!!.single().instance.uuid)
        assertEquals(1, repo.observeWeekSnapshot(listOf(spaceId), spaceId, week2).first().magnetInstancesByDay["2026-12-14"].orEmpty().size)
    }

    @Test
    fun attachesAndDetachesStandaloneDayNotesIndependentlyOfWeeklyPinnedNotes() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val normalContainerId = db.containerDao().insertLast(
            ContainerEntity(name = "Box", color = ContainerColor.Coral, spaceId = spaceId)
        )
        val normalFolderId = db.folderDao().insertLast(
            FolderEntity(name = "Inbox", containerId = normalContainerId)
        )
        val dayNoteUuid = "note-day-1"
        val weekNoteUuid = "note-week-1"
        val dayNoteId = db.noteDao().insertLast(
            NoteEntity(folderId = normalFolderId, title = "Compte-rendu", content = "body", uuid = dayNoteUuid)
        )
        db.noteDao().insertLast(
            NoteEntity(folderId = normalFolderId, title = "Courses semaine", content = "milk", uuid = weekNoteUuid)
        )

        val keychainContainerId = db.containerDao().insertLast(
            ContainerEntity(
                name = "Trousseau",
                color = ContainerColor.Blue,
                isEncrypted = true,
                isKeychain = true,
                spaceId = spaceId,
            )
        )
        val keychainFolderId = db.folderDao().insertLast(
            FolderEntity(name = "Logins", containerId = keychainContainerId)
        )
        db.noteDao().insertLast(
            NoteEntity(folderId = keychainFolderId, title = "Secret", content = "pw", uuid = "note-keychain")
        )

        val weekStart = AgendaDate(2026, 12, 7)
        val dayAttachmentUuid = repo.attachNoteToDay(spaceId, "2026-12-10", dayNoteUuid)
        repo.pinNote(spaceId, weekNoteUuid)

        // Idempotent attach on same day returns existing row UUID without creating a duplicate
        assertEquals(dayAttachmentUuid, repo.attachNoteToDay(spaceId, "2026-12-10", dayNoteUuid))

        // Same standalone note can also be attached to another day independently
        val secondDayAttachmentUuid = repo.attachNoteToDay(spaceId, "2026-12-11", dayNoteUuid)
        assertTrue(secondDayAttachmentUuid != dayAttachmentUuid)

        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        val dec10Notes = snap.dayNotesByDay["2026-12-10"].orEmpty()
        assertEquals(1, dec10Notes.size)
        assertEquals(dayNoteId, dec10Notes.single().noteId)
        assertEquals("Compte-rendu", dec10Notes.single().title)
        assertEquals("2026-12-10", dec10Notes.single().pinned.dateIso)
        assertEquals(1, snap.dayNotesByDay["2026-12-11"].orEmpty().size)
        assertEquals(listOf("Courses semaine"), snap.pinnedNotes.map { it.title })

        // Detaching from Dec 10 clears that day while keeping Dec 11 and the underlying standalone NoteEntity
        repo.unpinNote(dayAttachmentUuid)
        val afterDetach = repo.observeWeekSnapshot(listOf(spaceId), spaceId, weekStart).first()
        assertEquals(0, afterDetach.dayNotesByDay["2026-12-10"].orEmpty().size)
        assertEquals(1, afterDetach.dayNotesByDay["2026-12-11"].orEmpty().size)
        assertEquals("Compte-rendu", db.noteDao().getNoteById(dayNoteId).first()?.title)

        // Linkable notes list includes normal notes and excludes Keychain entries
        val linkableUuids = repo.observeLinkableNotes(listOf(spaceId)).first().map { it.noteUuid }
        assertTrue(dayNoteUuid in linkableUuids)
        assertTrue(weekNoteUuid in linkableUuids)
        assertFalse("note-keychain" in linkableUuids)
    }

    @Test
    fun deduplicatesDefaultTemplatesAndCleansUpUnusedSecondarySeeds() = runTest {
        val space1 = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val space2 = db.spaceDao().insertLast(SpaceEntity(name = "Pro"))
        repo.ensureDefaultTemplates(space1)
        repo.ensureDefaultTemplates(space2)
        val customUuid = repo.createMagnetTemplate(space2, "Client", "star", ContainerColor.Blue, 0)

        // Mark one seeded magnet on space2 as used by an active instance
        val sportSpace2Uuid = "default:$space2:sport"
        repo.placeMagnet(space2, sportSpace2Uuid, "2026-12-08")

        val weekStart = AgendaDate(2026, 12, 7)
        val beforeCleanup = repo.observeWeekSnapshot(listOf(space1, space2), space1, weekStart).first()
        // Deduplicated dock shows 8 defaults (preferring space1) + 1 custom magnet
        assertEquals(9, beforeCleanup.templates.size)
        assertEquals(space1, beforeCleanup.templates.first { it.uuid.endsWith(":sport") }.spaceId)
        assertTrue(beforeCleanup.templates.any { it.uuid == customUuid })

        // Cleanup soft-deletes unused secondary default seeds while keeping used sport and custom magnet
        repo.cleanupDuplicateDefaultTemplates(listOf(space1, space2), space1)
        val space2Templates = db.agendaDao().allTemplatesForSpace(space2).filter { it.deletedAt == null }
        assertEquals(setOf(sportSpace2Uuid, customUuid), space2Templates.map { it.uuid }.toSet())
    }

    @Test
    fun expandsLocalRecurringEventsAcrossFrequencies() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val origin = AgendaDate(2026, 12, 7) // Monday
        db.agendaDao().upsertCalendarEvent(
            AgendaCalendarEventCacheEntity(
                accountEmail = "",
                calendarId = "local",
                eventId = "local:weekdays",
                spaceId = spaceId,
                title = "Standup",
                startEpochMs = origin.toLocalEpochMillis(9, 0),
                endEpochMs = origin.toLocalEpochMillis(9, 30),
                recurrenceRule = AgendaEventRecurrence.Weekdays.rrule,
                updatedAt = 100L,
            )
        )
        db.agendaDao().upsertCalendarEvent(
            AgendaCalendarEventCacheEntity(
                accountEmail = "",
                calendarId = "local",
                eventId = "local:monthly",
                spaceId = spaceId,
                title = "Facture",
                startEpochMs = AgendaDate(2026, 11, 31.coerceAtMost(30)).toEpochDay() * 86_400_000L,
                endEpochMs = AgendaDate(2026, 11, 31.coerceAtMost(30)).plusDays(1).toEpochDay() * 86_400_000L,
                allDay = true,
                recurrenceRule = AgendaEventRecurrence.Monthly.rrule,
                updatedAt = 100L,
            )
        )

        val nextWeek = AgendaDate(2026, 12, 14) // Dec 14..20
        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, nextWeek).first()
        // Weekdays: Mon..Fri active, Sat & Sun skipped
        assertEquals(listOf("Standup"), snap.eventsByDay["2026-12-14"].orEmpty().map { it.event.title })
        assertEquals(listOf("Standup"), snap.eventsByDay["2026-12-18"].orEmpty().map { it.event.title })
        assertEquals(emptyList(), snap.eventsByDay["2026-12-19"].orEmpty().map { it.event.title })
        assertEquals(emptyList(), snap.eventsByDay["2026-12-20"].orEmpty().map { it.event.title })

        // Monthly on the 30th shows on Dec 30
        val endDecWeek = AgendaDate(2026, 12, 28)
        val snapDecEnd = repo.observeWeekSnapshot(listOf(spaceId), spaceId, endDecWeek).first()
        assertTrue(snapDecEnd.eventsByDay["2026-12-30"].orEmpty().any { it.event.title == "Facture" })
    }

    @Test
    fun continuousBoardHandlesStatusesExpirationArchivingAndDaySync() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val today = AgendaDate(2026, 12, 15)
        val viewedWeek = AgendaDate(2026, 12, 14)

        val tTodo = repo.addBoardTask(spaceId, "Devis client", AgendaBoardStatus.TODO, priority = true, dueDateIso = "2026-12-17")
        val tWait = repo.addBoardTask(spaceId, "Colis 27", AgendaBoardStatus.WAITING, dueDateIso = "2026-12-18")
        val tExpired = repo.addBoardTask(spaceId, "Appeler garage", AgendaBoardStatus.TODO, dueDateIso = "2026-12-12")
        val tDone = repo.addBoardTask(spaceId, "Domaine", AgendaBoardStatus.DONE)

        // Move tDone >7 days into the past for archiving check
        val eightDaysMs = 8L * 24 * 60 * 60 * 1000L
        fakeNow += eightDaysMs
        val tRecentDone = repo.addBoardTask(spaceId, "Maquette", AgendaBoardStatus.DONE)

        val snap1 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        assertEquals(listOf("Devis client"), snap1.boardTodoTasks.map { it.task.title })
        assertEquals(listOf("Colis 27"), snap1.boardWaitingTasks.map { it.task.title })
        assertEquals(listOf("Maquette"), snap1.boardDoneTasks.map { it.task.title })
        assertEquals(listOf("Appeler garage"), snap1.boardExpiredTasks.map { it.task.title })
        assertEquals(listOf("Domaine"), snap1.boardArchivedTasks.map { it.task.title })

        // Continuous across weeks: navigating to next week still preserves the exact board lists
        val snapOtherWeek = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek.plusDays(14), today).first()
        assertEquals(listOf(tTodo), snapOtherWeek.boardTodoTasks.map { it.task.uuid })
        assertEquals(listOf(tWait), snapOtherWeek.boardWaitingTasks.map { it.task.uuid })

        // Synced into day column above when dueDateIso falls inside viewed week
        assertEquals(listOf("Devis client"), snap1.dayTasksByDay["2026-12-17"].orEmpty().map { it.task.title })
        assertEquals(listOf("Colis 27"), snap1.dayTasksByDay["2026-12-18"].orEmpty().map { it.task.title })

        // Toggling done updates both board and day column
        repo.toggleTaskDone(tTodo)
        val snap2 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        assertTrue(snap2.boardDoneTasks.any { it.task.uuid == tTodo })
        assertTrue(snap2.dayTasksByDay["2026-12-17"].orEmpty().single().task.done)

        // Rescuing expired task to today moves it back to TODO
        repo.setTaskDueDate(tExpired, today.toIso())
        val snap3 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        assertEquals(emptyList(), snap3.boardExpiredTasks)
        assertTrue(snap3.boardTodoTasks.any { it.task.uuid == tExpired })

        // Clear/archive all visible done tasks
        val archivedCount = repo.archiveAllDoneBoardTasks(listOf(spaceId))
        assertEquals(2, archivedCount)
        val snap4 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        assertEquals(emptyList(), snap4.boardDoneTasks)
        assertTrue(snap4.boardArchivedTasks.any { it.task.uuid == tRecentDone })
        assertTrue(snap4.boardArchivedTasks.any { it.task.uuid == tDone })
    }

    @Test
    fun managesTaskSubtasksAndComputesCompletionPercent() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val today = AgendaDate(2026, 12, 15)
        val viewedWeek = AgendaDate(2026, 12, 14)

        val taskUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Carte d'identité",
            status = AgendaBoardStatus.TODO,
            subtasks = listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s1", "Photos d'identité", done = false),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s2", "Timbre fiscal", done = false),
            ),
        )

        val initialView = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(2, initialView.subtasks.size)
        assertEquals(0, initialView.subtaskCompletionPercent)

        val s3Id = repo.addTaskSubtask(taskUuid, "Prendre RDV mairie")
        assertTrue(s3Id.isNotEmpty())

        repo.toggleTaskSubtask(taskUuid, "s1")
        val afterOne = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(33, afterOne.subtaskCompletionPercent)

        repo.toggleTaskSubtask(taskUuid, "s2")
        val afterTwo = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(67, afterTwo.subtaskCompletionPercent)

        repo.toggleTaskSubtask(taskUuid, s3Id)
        val afterAll = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(100, afterAll.subtaskCompletionPercent)
        // Completing substeps does not unexpectedly move the card out of its column
        assertEquals(AgendaBoardStatus.TODO.wire, afterAll.task.boardStatus)

        repo.deleteTaskSubtask(taskUuid, "s1")
        repo.toggleTaskSubtask(taskUuid, "s2")
        val afterDeleteAndUncheck = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(2, afterDeleteAndUncheck.subtasks.size)
        assertEquals(50, afterDeleteAndUncheck.subtaskCompletionPercent)

        // Renaming a subtask trims whitespace, keeps done state & order, and ignores blank titles
        repo.renameTaskSubtask(taskUuid, "s2", "  Timbre fiscal (25€)  ")
        repo.renameTaskSubtask(taskUuid, "s2", "   ")
        val afterRename = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(listOf("Timbre fiscal (25€)", "Prendre RDV mairie"), afterRename.subtasks.map { it.title })
        assertEquals(listOf(false, true), afterRename.subtasks.map { it.done })

        // Updating title with subtasks = null preserves existing subtasks
        repo.updateBoardTask(taskUuid, "Passeport", priority = true, status = AgendaBoardStatus.TODO, dueDateIso = null)
        val afterTitleUpdate = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals("Passeport", afterTitleUpdate.task.title)
        assertEquals(2, afterTitleUpdate.subtasks.size)

        // Clearing subtasks via updateBoardTask sets completionPercent back to null
        repo.updateBoardTask(
            taskUuid = taskUuid,
            title = "Passeport",
            priority = true,
            status = AgendaBoardStatus.TODO,
            dueDateIso = null,
            subtasks = emptyList(),
        )
        val afterClear = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(emptyList(), afterClear.subtasks)
        assertEquals(null, afterClear.subtaskCompletionPercent)
    }

    @Test
    fun reordersSubtasksSchedulesIntoDaysAndAggregatesNotesOnParentTask() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Papiers", spaceId = spaceId))
        val parentNoteUuid = "note-parent"
        val subNote1Uuid = "note-sub-1"
        val subNote2Uuid = "note-sub-2"
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Dossier global", content = "main", uuid = parentNoteUuid))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Justificatif", content = "doc", uuid = subNote1Uuid))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Formulaire ANTS", content = "form", uuid = subNote2Uuid))

        val today = AgendaDate(2026, 12, 15)
        val viewedWeek = AgendaDate(2026, 12, 14) // Dec 14..20

        val taskUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Carte d'identité",
            status = AgendaBoardStatus.TODO,
            linkedNoteUuid = parentNoteUuid,
            subtasks = listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s1", "Pré-inscription", done = false),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s2", "RDV mairie", done = false),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s3", "Photos d'identité", done = false),
            ),
        )

        // 1) Reorder subtasks (move s3 to index 0)
        repo.reorderTaskSubtasks(taskUuid, listOf("s3", "s1", "s2"))
        val afterReorder = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals(listOf("s3", "s1", "s2"), afterReorder.subtasks.map { it.id })

        // 2) Schedule individual subtasks onto calendar days (including a past day -> parent must NOT expire!)
        repo.setTaskSubtaskDueDate(taskUuid, "s3", "2026-12-14") // past relative to Dec 15
        repo.setTaskSubtaskDueDate(taskUuid, "s2", "2026-12-17")
        repo.setTaskSubtaskDueDate(taskUuid, "s1", "2026-12-16")

        // 3) Attach notes to subtasks (including a duplicate of parentNoteUuid to verify deduplication)
        repo.linkNoteToSubtask(taskUuid, "s1", subNote1Uuid)
        repo.linkNoteToSubtask(taskUuid, "s2", subNote2Uuid)
        repo.linkNoteToSubtask(taskUuid, "s3", parentNoteUuid)

        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        // Parent remains in TODO (not expired)
        assertEquals(emptyList(), snap.boardExpiredTasks)
        val parentView = snap.boardTodoTasks.single { it.task.uuid == taskUuid }

        // Aggregated notes on parent (deduplicated: parentNoteUuid, subNote1Uuid, subNote2Uuid)
        assertEquals(
            listOf("Dossier global", "Justificatif", "Formulaire ANTS"),
            parentView.allLinkedNotes.map { it.title },
        )
        assertEquals(
            listOf(null, "s1", "s2"),
            parentView.allLinkedNotes.map { it.fromSubtaskId },
        )

        // Aggregated scheduled dates on parent
        assertEquals(listOf("2026-12-14", "2026-12-16", "2026-12-17"), parentView.scheduledSubtasks.map { it.subtask.dueDateIso })
        assertEquals("2026-12-14", parentView.nextSubtaskDueDateIso)
        assertEquals("2026-12-17", parentView.latestSubtaskDueDateIso)

        // Day column snapshot contains scheduled subtasks with parent title and resolved note
        val dec17Subs = snap.daySubtasksByDay["2026-12-17"].orEmpty()
        assertEquals(1, dec17Subs.size)
        assertEquals("s2", dec17Subs.single().subtaskView.subtask.id)
        assertEquals("Carte d'identité", dec17Subs.single().parentTaskTitle)
        assertEquals("Formulaire ANTS", dec17Subs.single().subtaskView.linkedNoteTitle)

        // Completing s3 shifts nextSubtaskDueDateIso to earliest open scheduled subtask (2026-12-16)
        repo.toggleTaskSubtask(taskUuid, "s3")
        val afterDoneS3 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today)
            .first().boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals("2026-12-16", afterDoneS3.nextSubtaskDueDateIso)

        // Clearing s2's scheduled date removes it from Dec 17
        repo.setTaskSubtaskDueDate(taskUuid, "s2", null)
        val afterClearDate = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        assertEquals(emptyList(), afterClearDate.daySubtasksByDay["2026-12-17"].orEmpty())
    }

    @Test
    fun linkAttachmentsToTasksAndSubtasksReportsHostNotesAndSurvivesMigration24To25() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Admin", spaceId = spaceId))
        val keychainContainer = db.containerDao().insertLast(
            ContainerEntity(name = "Trousseau", spaceId = spaceId, isKeychain = true, isEncrypted = true)
        )
        val keychainFolder = db.folderDao().insertLast(FolderEntity(name = "Secrets", containerId = keychainContainer))

        val attPdf = "11111111-1111-4111-8111-111111111111.pdf"
        val attImg = "22222222-2222-4222-8222-222222222222.png"
        val attSecret = "33333333-3333-4333-8333-333333333333.pdf"

        val note1Uuid = "note-host-1"
        val note2Uuid = "note-host-2"
        db.noteDao().insertLast(
            NoteEntity(
                folderId = folderId,
                uuid = note1Uuid,
                title = "Factures 2026",
                content = "![EDF novembre]($attPdf)\n[Site EDF](https://edf.fr)",
            )
        )
        db.noteDao().insertLast(
            NoteEntity(
                folderId = folderId,
                uuid = note2Uuid,
                title = "Photos identité",
                content = "![Planche ANTS]($attImg)\n![Copie EDF]($attPdf)",
            )
        )
        db.noteDao().insertLast(
            NoteEntity(
                folderId = keychainFolder,
                uuid = "note-keychain",
                title = "Mots de passe",
                content = "![Secret]($attSecret)",
            )
        )
        db.documentFileDao().upsert(
            DocumentFileEntity(
                fileName = "facture-edf.pdf",
                filePath = "/tmp/storage/$attPdf",
                fileExtension = "pdf",
                fileSize = 1024L,
                uploadedInstant = Instant.fromEpochMilliseconds(fakeNow),
                fileDescription = null,
            )
        )

        val linkable = repo.observeLinkableAttachments(listOf(spaceId)).first()
        // Keychain attachments and https links must NOT appear
        assertEquals(setOf(attPdf, attImg), linkable.map { it.storedName }.toSet())
        val pdfItem = linkable.single { it.storedName == attPdf }
        val imgItem = linkable.single { it.storedName == attImg }
        assertEquals("facture-edf.pdf", pdfItem.displayName)
        assertEquals(listOf("Factures 2026", "Photos identité"), pdfItem.hostNotes.map { it.title })
        assertEquals("Planche ANTS", imgItem.displayName)
        assertEquals(listOf("Photos identité"), imgItem.hostNotes.map { it.title })

        val today = AgendaDate(2026, 12, 15)
        val viewedWeek = AgendaDate(2026, 12, 14)
        val taskUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Renouveler carte",
            status = AgendaBoardStatus.TODO,
            subtasks = listOf(
                AgendaSubtask("s1", "Fournir justificatif", done = false),
                AgendaSubtask("s2", "Joindre photo", done = false),
            ),
        )

        // Link PJ to subtask s1 -> global parent task reports both host notes where attPdf lives!
        repo.linkAttachmentToSubtask(taskUuid, "s1", attPdf, "facture-edf.pdf")
        repo.linkAttachmentToSubtask(taskUuid, "s2", attImg, "Planche ANTS")

        val snap1 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        val tv1 = snap1.boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals("facture-edf.pdf", tv1.subtaskViews[0].linkedAttachment?.displayName)
        assertEquals("Planche ANTS", tv1.subtaskViews[1].linkedAttachment?.displayName)
        // Host notes are deduplicated across PJs ("Photos identité" appears only once even though both PJs reference it)
        assertEquals(listOf("Factures 2026", "Photos identité"), tv1.allLinkedNotes.map { it.title })
        assertEquals(listOf("facture-edf.pdf", "facture-edf.pdf"), tv1.allLinkedNotes.map { it.fromAttachmentLabel })
        assertEquals(setOf(attPdf, attImg), tv1.allLinkedAttachments.map { it.storedName }.toSet())

        // Unlinking s1's PJ leaves only note2Uuid (from s2's attImg)
        repo.linkAttachmentToSubtask(taskUuid, "s1", null)
        val snap2 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        val tv2 = snap2.boardTodoTasks.single { it.task.uuid == taskUuid }
        assertNull(tv2.subtaskViews[0].linkedAttachment)
        assertEquals(listOf("Photos identité"), tv2.allLinkedNotes.map { it.title })

        // Linking a PJ directly to the parent task reports its host notes too
        repo.linkAttachmentToTask(taskUuid, attPdf)
        val snap3 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        val tv3 = snap3.boardTodoTasks.single { it.task.uuid == taskUuid }
        assertEquals("facture-edf.pdf", tv3.linkedAttachment?.displayName)
        assertEquals(listOf("Factures 2026", "Photos identité"), tv3.allLinkedNotes.map { it.title })

        repo.linkAttachmentToTask(taskUuid, null)
        val snap4 = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, today).first()
        assertNull(snap4.boardTodoTasks.single { it.task.uuid == taskUuid }.linkedAttachment)

        // Verify MIGRATION_24_25 upgrades v24 schema without losing rows
        val dir = Files.createTempDirectory("noteelus-mig25")
        val dbFile = dir.resolve("v24.db").toFile()
        try {
            val conn = BundledSQLiteDriver().open(dbFile.absolutePath)
            try {
                conn.execSQL("PRAGMA user_version = 24")
                conn.execSQL(
                    "CREATE TABLE IF NOT EXISTS `agenda_task` (" +
                        "`uuid` TEXT NOT NULL PRIMARY KEY, " +
                        "`spaceId` INTEGER NOT NULL, " +
                        "`dateIso` TEXT, `weekIso` TEXT, `title` TEXT NOT NULL, " +
                        "`done` INTEGER NOT NULL DEFAULT 0, `priority` INTEGER NOT NULL DEFAULT 0, " +
                        "`linkedNoteUuid` TEXT, `position` INTEGER NOT NULL DEFAULT 0, " +
                        "`updatedAt` INTEGER NOT NULL DEFAULT 0, `deletedAt` INTEGER, " +
                        "`boardStatus` TEXT, `dueDateIso` TEXT, `completedAt` INTEGER, `subtasksJson` TEXT)"
                )
                conn.execSQL(
                    "INSERT INTO `agenda_task` (`uuid`, `spaceId`, `title`) VALUES ('legacy-t1', 1, 'Tâche existante')"
                )
                MIGRATION_24_25.migrate(conn)
                conn.prepare("SELECT `uuid`, `title`, `linkedAttachmentName` FROM `agenda_task` WHERE `uuid` = 'legacy-t1'").use { st ->
                    assertTrue(st.step())
                    assertEquals("legacy-t1", st.getText(0))
                    assertEquals("Tâche existante", st.getText(1))
                    assertTrue(st.isNull(2))
                }
            } finally {
                conn.close()
            }
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun linkingEventsAndTasksResolvesAggregatesDeduplicatesAndMigrates25To26() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val folderId = db.folderDao().insertLast(FolderEntity(name = "Dossier", spaceId = spaceId))
        val noteId = db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Dégats des eaux", content = ""))
        val note = db.noteDao().getNoteById(noteId).first()!!

        val day = AgendaDate(2026, 12, 15)
        val viewedWeek = day.weekStartMonday()
        val evStart = day.toLocalEpochMillis(9, 0)
        val evEnd = day.toLocalEpochMillis(11, 0)
        // Insert duplicate cached rows: "local" + "primary" + real email calendar ID
        db.agendaDao().upsertCalendarEvents(
            listOf(
                AgendaCalendarEventCacheEntity(
                    accountEmail = "",
                    calendarId = "local",
                    eventId = "local:old-1",
                    spaceId = spaceId,
                    title = "Plombier",
                    startEpochMs = evStart,
                    endEpochMs = evEnd,
                    colorHex = null,
                    updatedAt = 100L,
                ),
                AgendaCalendarEventCacheEntity(
                    accountEmail = "perso@example.com",
                    calendarId = "primary",
                    eventId = "gcal-plombier",
                    spaceId = spaceId,
                    title = "Plombier",
                    startEpochMs = evStart,
                    endEpochMs = evEnd,
                    colorHex = null,
                    updatedAt = 200L,
                ),
                AgendaCalendarEventCacheEntity(
                    accountEmail = "perso@example.com",
                    calendarId = "perso@example.com",
                    eventId = "gcal-plombier",
                    spaceId = spaceId,
                    title = "Plombier",
                    startEpochMs = evStart,
                    endEpochMs = evEnd,
                    colorHex = "#6ab04c",
                    updatedAt = 300L,
                ),
            )
        )
        // Note link was attached to the legacy local event ID
        repo.linkNoteToCalendarEvent(spaceId, "local", "local:old-1", note.uuid)

        val otherTaskUuid = repo.addBoardTask(spaceId, "Appeler assurance", dueDateIso = "2026-12-16")
        val parentTaskUuid = repo.addBoardTask(
            spaceId = spaceId,
            title = "Gérer fuite",
            subtasks = listOf(
                AgendaSubtask(id = "s1", title = "Intervention"),
                AgendaSubtask(id = "s2", title = "Suivi"),
            ),
        )
        repo.linkEventToSubtask(parentTaskUuid, "s1", "perso@example.com", "gcal-plombier", "Plombier")
        repo.linkTaskToSubtask(parentTaskUuid, "s2", otherTaskUuid, "Appeler assurance")
        repo.linkEventToTask(parentTaskUuid, "perso@example.com", "gcal-plombier") // deduplicated with s1
        repo.linkTaskToTask(parentTaskUuid, otherTaskUuid) // deduplicated with s2

        val snap = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, day).first()
        // Calendar display deduplicated to the single real-calendar Plombier with preserved note link
        val dayEvents = snap.eventsByDay[day.toIso()].orEmpty()
        assertEquals(1, dayEvents.size)
        assertEquals("#6ab04c", dayEvents.single().event.colorHex)
        assertEquals(noteId, dayEvents.single().linkedNoteId)

        val tv = snap.boardTodoTasks.single { it.task.uuid == parentTaskUuid }
        assertEquals("Plombier", tv.linkedEvent?.title)
        assertEquals("Appeler assurance", tv.linkedTask?.title)
        assertEquals(listOf("Plombier"), tv.allLinkedEvents.map { it.event.title })
        assertEquals(listOf("Appeler assurance"), tv.allLinkedTasks.map { it.task.title })
        assertEquals("Plombier", tv.subtaskViews[0].linkedEvent?.title)
        assertEquals("Appeler assurance", tv.subtaskViews[1].linkedTask?.title)

        val linkableEvents = repo.observeLinkableEvents(listOf(spaceId)).first()
        assertEquals(1, linkableEvents.size)
        val linkableTasks = repo.observeLinkableTasks(listOf(spaceId)).first()
        assertTrue(linkableTasks.any { it.uuid == otherTaskUuid })

        // Unlink checks
        repo.linkEventToTask(parentTaskUuid, null, null)
        repo.linkTaskToTask(parentTaskUuid, null)
        repo.linkEventToSubtask(parentTaskUuid, "s1", null, null)
        repo.linkTaskToSubtask(parentTaskUuid, "s2", null)
        val snapAfter = repo.observeWeekSnapshot(listOf(spaceId), spaceId, viewedWeek, day).first()
        val tvAfter = snapAfter.boardTodoTasks.single { it.task.uuid == parentTaskUuid }
        assertEquals(emptyList(), tvAfter.allLinkedEvents)
        assertEquals(emptyList(), tvAfter.allLinkedTasks)

        // Verify MIGRATION_25_26 upgrades v25 schema cleanly without losing rows
        val dir = Files.createTempDirectory("noteelus-mig26")
        val dbFile = dir.resolve("v25.db").toFile()
        try {
            val conn = BundledSQLiteDriver().open(dbFile.absolutePath)
            try {
                conn.execSQL("PRAGMA user_version = 25")
                conn.execSQL(
                    "CREATE TABLE IF NOT EXISTS `agenda_task` (" +
                        "`uuid` TEXT NOT NULL PRIMARY KEY, `spaceId` INTEGER NOT NULL, " +
                        "`dateIso` TEXT, `weekIso` TEXT, `title` TEXT NOT NULL, " +
                        "`done` INTEGER NOT NULL DEFAULT 0, `priority` INTEGER NOT NULL DEFAULT 0, " +
                        "`linkedNoteUuid` TEXT, `linkedAttachmentName` TEXT, `position` INTEGER NOT NULL DEFAULT 0, " +
                        "`updatedAt` INTEGER NOT NULL DEFAULT 0, `deletedAt` INTEGER, " +
                        "`boardStatus` TEXT, `dueDateIso` TEXT, `completedAt` INTEGER, `subtasksJson` TEXT)"
                )
                conn.execSQL("INSERT INTO `agenda_task` (`uuid`, `spaceId`, `title`) VALUES ('v25-t1', 1, 'Tâche v25')")
                MIGRATION_25_26.migrate(conn)
                conn.prepare(
                    "SELECT `uuid`, `title`, `linkedEventCalendarId`, `linkedEventId`, `linkedTaskUuid` FROM `agenda_task` WHERE `uuid` = 'v25-t1'"
                ).use { st ->
                    assertTrue(st.step())
                    assertEquals("v25-t1", st.getText(0))
                    assertEquals("Tâche v25", st.getText(1))
                    assertTrue(st.isNull(2))
                    assertTrue(st.isNull(3))
                    assertTrue(st.isNull(4))
                }

                // Verify MIGRATION_26_27 creates agenda_google_task_sync without losing rows
                MIGRATION_26_27.migrate(conn)
                conn.execSQL(
                    "INSERT INTO `agenda_google_task_sync` (" +
                        "`accountEmail`, `localKey`, `spaceId`, `taskUuid`, `subtaskId`, " +
                        "`taskListId`, `googleTaskId`, `lastSyncedTitle`, `lastSyncedDueIso`, " +
                        "`lastSyncedDone`, `lastSyncedLocalUpdatedAt`, `lastSyncedRemoteUpdatedAt`" +
                    ") VALUES ('perso@example.com', 'task:v25-t1', 1, 'v25-t1', NULL, '@default', 'g1', 'Tâche v25', '2026-12-16', 0, 100, 200)"
                )
                conn.prepare(
                    "SELECT `googleTaskId`, `lastSyncedDueIso` FROM `agenda_google_task_sync` WHERE `accountEmail` = 'perso@example.com' AND `localKey` = 'task:v25-t1'"
                ).use { st ->
                    assertTrue(st.step())
                    assertEquals("g1", st.getText(0))
                    assertEquals("2026-12-16", st.getText(1))
                }

                // Verify MIGRATION_27_28 adds remindersEnabled=0 (non-retroactive) to tasks & calendar events without losing rows
                conn.execSQL(
                    "CREATE TABLE IF NOT EXISTS `agenda_calendar_event_cache` (" +
                        "`accountEmail` TEXT NOT NULL, `calendarId` TEXT NOT NULL, `eventId` TEXT NOT NULL, " +
                        "`spaceId` INTEGER NOT NULL, `title` TEXT NOT NULL, `startEpochMs` INTEGER NOT NULL, " +
                        "`endEpochMs` INTEGER NOT NULL, `allDay` INTEGER NOT NULL DEFAULT 0, `timeZone` TEXT NOT NULL, " +
                        "`colorHex` TEXT, `location` TEXT, `etag` TEXT, `dirtyOp` TEXT, `updatedAt` INTEGER NOT NULL, " +
                        "`recurrenceRule` TEXT, PRIMARY KEY(`accountEmail`, `calendarId`, `eventId`))"
                )
                conn.execSQL(
                    "INSERT INTO `agenda_calendar_event_cache` (`accountEmail`, `calendarId`, `eventId`, `spaceId`, `title`, `startEpochMs`, `endEpochMs`, `allDay`, `timeZone`, `updatedAt`) " +
                        "VALUES ('perso@example.com', 'primary', 'ev-v27', 1, 'Ancien RDV', 1000, 2000, 0, 'UTC', 100)"
                )
                MIGRATION_27_28.migrate(conn)
                conn.prepare("SELECT `remindersEnabled` FROM `agenda_task` WHERE `uuid` = 'v25-t1'").use { st ->
                    assertTrue(st.step())
                    assertEquals(0L, st.getLong(0))
                }
                conn.prepare("SELECT `remindersEnabled` FROM `agenda_calendar_event_cache` WHERE `eventId` = 'ev-v27'").use { st ->
                    assertTrue(st.step())
                    assertEquals(0L, st.getLong(0))
                }
            } finally {
                conn.close()
            }
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun updateDayTaskAndLinkableEventsExposeEntityForDirectEditing() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val taskUuid = repo.addDayTask(
            spaceId = spaceId,
            dateIso = "2026-12-16",
            title = "Appeler la mairie",
            priority = false,
            subtasks = listOf(AgendaSubtask(id = "s1", title = "Trouver le numéro")),
        )
        repo.updateDayTask(
            taskUuid = taskUuid,
            title = "Appeler la mairie (état civil)",
            priority = true,
            subtasks = listOf(
                AgendaSubtask(id = "s1", title = "Trouver le numéro", done = true),
                AgendaSubtask(id = "s2", title = "Confirmer horaires"),
            ),
        )
        val updated = repo.getTaskEntityByUuid(taskUuid)
        assertEquals("Appeler la mairie (état civil)", updated?.title)
        assertEquals(true, updated?.priority)
        assertNull(updated?.boardStatus)
        assertEquals("2026-12-16", updated?.dateIso)

        val date = AgendaDate(2026, 12, 17)
        val evEntity = AgendaCalendarEventCacheEntity(
            accountEmail = "perso@example.com",
            calendarId = "primary",
            eventId = "ev-mairie",
            spaceId = spaceId,
            title = "Retrait CNI",
            startEpochMs = date.toLocalEpochMillis(17, 0),
            endEpochMs = date.toLocalEpochMillis(18, 0),
            allDay = false,
            colorHex = "#6ab04c",
        )
        db.agendaDao().upsertCalendarEvent(evEntity)
        val linkables = repo.observeLinkableEvents(listOf(spaceId)).first()
        val matched = linkables.single { it.eventId == "ev-mairie" }
        assertEquals(evEntity, matched.eventEntity)
    }

    @Test
    fun cleanupDuplicateTasksRemovesBareDuplicatesPhantomSubtasksAndStaleClones() = runTest {
        val space1 = db.spaceDao().insertLast(SpaceEntity(name = "MySpace"))
        val space2 = db.spaceDao().insertLast(SpaceEntity(name = "Poubelle"))

        val richIdCard = repo.addBoardTask(space1, "Carte d'identité renouvellement", linkedNoteUuid = "note-id")
        repo.addTaskSubtask(richIdCard, "Photos d'identité")
        val bareIdCardDup = repo.addBoardTask(space2, "Carte d'identité renouvellement")
        val phantomPhotos1 = repo.addBoardTask(space1, "Photos d'identité")
        val phantomPhotos2 = repo.addBoardTask(space2, "Photos d'identité")

        // Two distinct dated tasks with the same title must BOTH survive
        val call1 = repo.addBoardTask(space1, "Appeler maman", dueDateIso = "2026-12-16")
        val call2 = repo.addBoardTask(space1, "Appeler maman", dueDateIso = "2026-12-23")

        // Stale bare clone older than a tombstone for the same title
        val staleClone = repo.addBoardTask(space1, "Vérifier Branding OAuth")
        val tombstoneUuid = repo.addBoardTask(space1, "Vérifier Branding OAuth")
        val tombstoneTime = db.agendaDao().taskByUuid(staleClone)!!.updatedAt + 5_000L
        db.agendaDao().upsertTask(
            db.agendaDao().taskByUuid(tombstoneUuid)!!.copy(deletedAt = tombstoneTime, updatedAt = tombstoneTime)
        )

        repo.cleanupDuplicateTasks(listOf(space1, space2))

        val remaining = db.agendaDao().allActiveTasksForSpace(space1) + db.agendaDao().allActiveTasksForSpace(space2)
        assertEquals(setOf(richIdCard, call1, call2), remaining.map { it.uuid }.toSet())
        assertTrue(db.agendaDao().taskByUuid(bareIdCardDup)?.deletedAt != null)
        assertTrue(db.agendaDao().taskByUuid(phantomPhotos1)?.deletedAt != null)
        assertTrue(db.agendaDao().taskByUuid(phantomPhotos2)?.deletedAt != null)
        assertTrue(db.agendaDao().taskByUuid(staleClone)?.deletedAt != null)
    }
}
