package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
}
