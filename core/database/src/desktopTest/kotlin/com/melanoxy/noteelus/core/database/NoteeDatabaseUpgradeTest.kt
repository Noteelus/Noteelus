package com.melanoxy.noteelus.core.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.SEALED_ROW_TRIGGERS
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.database.entities.drive.ExplorerOrderSyncEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NoteeDatabaseUpgradeTest {

    private val directory = createTempDirectory().toFile()
    private val databasePath = File(directory, NOTEE_DATABASE_NAME).path

    @AfterTest
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    private fun openDatabase(): NoteeDatabase {
        return Room.databaseBuilder<NoteeDatabase>(name = databasePath).buildNoteeDatabase()
    }

    private fun <T> withoutRoom(block: (SQLiteConnection) -> T): T {
        return BundledSQLiteDriver().open(databasePath).use(block)
    }

    private fun SQLiteConnection.readLong(sql: String): Long {
        return prepare(sql).use { statement ->
            statement.step()
            statement.getLong(0)
        }
    }

    private val schemas = RepoPaths.inModule("schemas/${NoteeDatabase::class.qualifiedName}")

    // The version Room exported last, so that a new version needs no edit here
    private val currentVersion = schemas.listFiles().orEmpty().maxOf { it.nameWithoutExtension.toInt() }

    private fun schemaOf(version: Int) =
        Json.parseToJsonElement(File(schemas, "$version.json").readText()).jsonObject.getValue("database").jsonObject

    private fun SQLiteConnection.assertAtCurrentSchema() {
        assertEquals(currentVersion.toLong(), readLong("PRAGMA user_version"))
        val identityHash = schemaOf(currentVersion).getValue("identityHash").jsonPrimitive.content
        assertEquals(listOf(listOf(identityHash)), readRows("SELECT identity_hash FROM room_master_table"))
    }

    // The guards an install of that version had: none on a table or a column that came later
    private fun SQLiteConnection.createSealedRowGuards(version: Int) {
        SEALED_ROW_TRIGGERS
            .filterNot { version < 12 && it.contains("isKeychain") }
            .filterNot { version < 24 && it.contains("ON semantic_vector") }
            .forEach { execSQL(it) }
    }

    // The file an install of that version left behind, built from its committed schema
    private fun writeDatabaseFromSchema(version: Int) {
        val database = schemaOf(version)

        withoutRoom { connection ->
            database.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                val tableName = entity.getValue("tableName").jsonPrimitive.content
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(entity) + indices).forEach {
                    val createSql = it.getValue("createSql").jsonPrimitive.content
                    connection.execSQL(createSql.replace("\${TABLE_NAME}", tableName))
                }
            }
            database.getValue("setupQueries").jsonArray.forEach {
                connection.execSQL(it.jsonPrimitive.content)
            }
            connection.execSQL("PRAGMA user_version = $version")
        }
    }

    // Every version before the encrypted containers held test data only: each starts empty, and
    // keeps what is written into it from then on
    @Test
    fun everyOlderDatabaseStartsEmptyAtVersion10AndKeepsWorking() = runTest {
        for (version in 1..9) {
            directory.listFiles()?.forEach { it.delete() }
            writeDatabaseFromSchema(version)
            if (version >= 6) {
                withoutRoom { connection ->
                    connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position) VALUES (1, 'Old', 0, 'f', 0, 0)")
                    connection.execSQL(
                        "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) " +
                            "VALUES (1, 1, 'Old', '', 0, 0, 'n', 0, 0)"
                    )
                }
            }

            val wiped = openDatabase()
            assertEquals(emptyList(), wiped.folderDao().getAllFoldersFlow().first(), "version $version")
            val containerId = wiped.containerDao().insertLast(ContainerEntity(name = "Box"))
            val folderId = wiped.folderDao().insertLast(FolderEntity(name = "New", containerId = containerId))
            wiped.noteDao().insertLast(NoteEntity(folderId = folderId, title = "New", content = ""))
            wiped.close()

            val reopened = openDatabase()
            assertEquals(listOf(containerId), reopened.folderDao().getAllFoldersFlow().first().map { it.containerId })
            assertEquals(1, reopened.noteDao().getNotesAssociatedWithAFolderFlow(folderId).first().size)
            reopened.close()
            withoutRoom { it.assertAtCurrentSchema() }
        }
    }

    // Every column of every row, deleted ones too, as the table holds it
    private fun SQLiteConnection.readRows(sql: String): List<List<String?>> {
        return prepare(sql).use { statement ->
            buildList {
                while (statement.step()) {
                    add((0 until statement.getColumnCount()).map { if (statement.isNull(it)) null else statement.getText(it) })
                }
            }
        }
    }

    @Test
    fun aFreshInstallHasTheCurrentSchemaAsExported() = runTest {
        writeDatabaseWithOneFolder()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
            // The guard of encrypted containers comes with the file, not with Room's schema
            assertEquals(
                listOf(
                    "plainSemanticInsert",
                    "plainSemanticUpdate",
                    "sealedFolderInsert",
                    "sealedFolderUpdate",
                    "sealedKeychainInsert",
                    "sealedKeychainUpdate",
                    "sealedNoteInsert",
                    "sealedNoteUpdate",
                    "sealedSemanticInsert",
                    "sealedSemanticUpdate",
                ),
                connection.readRows("SELECT name FROM sqlite_master WHERE type = 'trigger' ORDER BY name").map { it.single() },
            )
        }
    }

    @Test
    fun aVersion11DatabaseMigratesToVersion12PreservingData() = runTest {
        writeDatabaseFromSchema(11)
        withoutRoom { connection ->
            connection.createSealedRowGuards(11)
            connection.execSQL("INSERT INTO space (id, name, uuid, position, creationInstant, updatedInstant) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 0, 10, 100)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box11', 'Coral', 100, 'c11', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder11', 100, 'f11', 10, 0, 1, 1)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'Note11', 'kept body', 10, 100, 'n11', 0, 0)")
        }

        val database = openDatabase()
        assertEquals("Note11", database.noteDao().getNoteById(1).first()?.title)
        assertEquals("kept body", database.noteDao().getNoteById(1).first()?.content)
        database.sharedDriveDao().upsertSharedOut(
            com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity(
                accountKey = "",
                itemKind = com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE,
                itemUuid = "n11",
                driveFileId = "df11",
                manifestFileId = "mf11",
                shareUrl = "https://drive.google.com/file/d/mf11/view?usp=sharing",
                sharedAtMillis = 500L,
            )
        )
        assertEquals("mf11", database.sharedDriveDao().allSharedOut().single().manifestFileId)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion12DatabaseMigratesToVersion13KeepingSharedState() = runTest {
        writeDatabaseFromSchema(12)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box12', 'Coral', 100, 'c12', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder12', 100, 'f12', 10, 0, 1, 1)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'Note12', 'body', 10, 100, 'n12', 0, 0)")
            connection.execSQL(
                "INSERT INTO sharedOut (accountKey, itemKind, itemUuid, driveFileId, manifestFileId, shareUrl, sharedAttachmentIdsCsv, sharedAtMillis) " +
                    "VALUES ('', 'note', 'n12', 'df12', 'mf12', 'https://drive.google.com/file/d/mf12/view?usp=sharing', '', 500)"
            )
            connection.execSQL(
                "INSERT INTO sharedLink (id, manifestFileId, kind, title, localNoteId) VALUES (1, 'rmf12', 'note', 'Remote12', 1)"
            )
            connection.execSQL(
                "INSERT INTO sharedRemoteItem (sharedLinkId, remoteKey, kind, localId, title, revision, updatedAtMillis) " +
                    "VALUES (1, 'note:n12', 'note', 1, 'Remote12', 'r1', 400)"
            )
        }

        val database = openDatabase()
        val out = database.sharedDriveDao().allSharedOut().single()
        assertEquals("mf12", out.manifestFileId)
        assertEquals("read_only", out.accessMode)
        assertEquals("", out.collaboratorManifestIdsCsv)
        val link = database.sharedDriveDao().allSharedLinks().single()
        assertEquals("read_only", link.accessMode)
        assertEquals(null, link.contributorManifestFileId)
        val remote = database.sharedDriveDao().remoteItems(1).single()
        assertEquals("", remote.baseContentMd5)
        assertEquals("", remote.baseContent)
        database.close()

        withoutRoom { it.assertAtCurrentSchema() }
    }

    @Test
    fun aVersion18DatabaseMigratesToVersion19PreservingDataAndCreatingAgendaTables() = runTest {
        writeDatabaseFromSchema(18)
        withoutRoom { connection ->
            connection.createSealedRowGuards(18)
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box18', 'Coral', 100, 'c18', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder18', 100, 'f18', 10, 0, 1, NULL)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'Note18', 'kept v18', 10, 100, 'n18', 0, 0)")
        }

        val database = openDatabase()
        val note = database.noteDao().getNoteById(1).first()
        assertEquals("Note18", note?.title)
        assertEquals("kept v18", note?.content)
        database.agendaDao().upsertTemplate(
            com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetTemplateEntity(
                uuid = "t-v19",
                spaceId = 1L,
                label = "Sport",
                iconKey = "run",
                color = "Green",
                updatedAt = 123L,
            )
        )
        assertEquals(1, database.agendaDao().templateCountForSpace(1L))
        database.close()

        withoutRoom { it.assertAtCurrentSchema() }
    }

    @Test
    fun aVersion19DatabaseMigratesToVersion20PreservingPinnedNotesAndAddingDateIso() = runTest {
        writeDatabaseFromSchema(19)
        withoutRoom { connection ->
            connection.createSealedRowGuards(19)
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box19', 'Coral', 100, 'c19', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder19', 100, 'f19', 10, 0, 1, NULL)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'WeekNote', 'weekly', 10, 100, 'n-week', 0, 0)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (2, 1, 'DayNote', 'daily', 10, 100, 'n-day', 1, 0)")
            connection.execSQL(
                "INSERT INTO agenda_pinned_note (uuid, spaceId, noteUuid, position, updatedAt, deletedAt) " +
                    "VALUES ('p-v19', 1, 'n-week', 0, 100, NULL)"
            )
        }

        val database = openDatabase()
        val weeklyPinned = database.agendaDao().observePinnedNotes(listOf(1L)).first()
        assertEquals(listOf("p-v19"), weeklyPinned.map { it.uuid })
        assertEquals(null, weeklyPinned.single().dateIso)

        database.agendaDao().upsertPinnedNote(
            AgendaPinnedNoteEntity(
                uuid = "p-day",
                spaceId = 1L,
                noteUuid = "n-day",
                dateIso = "2026-12-10",
                position = 0,
                updatedAt = 200L,
            )
        )
        val dayNotes = database.agendaDao().observeDayNotesInRange(listOf(1L), "2026-12-07", "2026-12-13").first()
        assertEquals(listOf("p-day"), dayNotes.map { it.uuid })
        assertEquals("2026-12-10", dayNotes.single().dateIso)
        assertEquals(listOf("p-v19"), database.agendaDao().observePinnedNotes(listOf(1L)).first().map { it.uuid })
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion20DatabaseMigratesToVersion21PreservingEventsAndAddingRecurrenceRule() = runTest {
        writeDatabaseFromSchema(20)
        withoutRoom { connection ->
            connection.createSealedRowGuards(20)
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL(
                "INSERT INTO agenda_calendar_event_cache " +
                    "(accountEmail, calendarId, eventId, spaceId, title, startEpochMs, endEpochMs, allDay, timeZone, colorHex, location, etag, dirtyOp, updatedAt) " +
                    "VALUES ('', 'local', 'local:1', 1, 'Standup', 1000, 2000, 0, 'UTC', NULL, NULL, NULL, NULL, 100)"
            )
        }

        val database = openDatabase()
        val kept = database.agendaDao().calendarEventByKey("", "local", "local:1")
        assertEquals("Standup", kept?.title)
        assertEquals(null, kept?.recurrenceRule)

        database.agendaDao().upsertCalendarEvent(
            AgendaCalendarEventCacheEntity(
                accountEmail = "",
                calendarId = "local",
                eventId = "local:2",
                spaceId = 1L,
                title = "Weekly Sync",
                startEpochMs = 1000L,
                endEpochMs = 2000L,
                recurrenceRule = "RRULE:FREQ=WEEKLY",
                updatedAt = 200L,
            )
        )
        val recurring = database.agendaDao().calendarEventByKey("", "local", "local:2")
        assertEquals("RRULE:FREQ=WEEKLY", recurring?.recurrenceRule)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion21DatabaseMigratesToVersion22PreservingAgendaTasksAndNormalizingBoardStatus() = runTest {
        writeDatabaseFromSchema(21)
        withoutRoom { connection ->
            connection.createSealedRowGuards(21)
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL(
                "INSERT INTO agenda_task (uuid, spaceId, dateIso, weekIso, title, done, priority, position, updatedAt) " +
                    "VALUES ('wk-open', 1, NULL, '2026-W50', 'Weekly open', 0, 1, 0, 500)"
            )
            connection.execSQL(
                "INSERT INTO agenda_task (uuid, spaceId, dateIso, weekIso, title, done, priority, position, updatedAt) " +
                    "VALUES ('wk-done', 1, NULL, '2026-W50', 'Weekly done', 1, 0, 1, 600)"
            )
            connection.execSQL(
                "INSERT INTO agenda_task (uuid, spaceId, dateIso, weekIso, title, done, priority, position, updatedAt) " +
                    "VALUES ('day-task', 1, '2026-12-10', '2026-W50', 'Day only', 0, 0, 2, 700)"
            )
        }

        val database = openDatabase()
        val wkOpen = database.agendaDao().taskByUuid("wk-open")
        val wkDone = database.agendaDao().taskByUuid("wk-done")
        val dayOnly = database.agendaDao().taskByUuid("day-task")
        assertEquals("TODO", wkOpen?.boardStatus)
        assertEquals(null, wkOpen?.completedAt)
        assertEquals("DONE", wkDone?.boardStatus)
        assertEquals(600L, wkDone?.completedAt)
        assertEquals("Day only", dayOnly?.title)
        assertEquals("TODO", dayOnly?.boardStatus)
        assertEquals("2026-12-10", dayOnly?.dueDateIso)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion22DatabaseMigratesToVersion23AddingSubtasksJson() = runTest {
        writeDatabaseFromSchema(22)
        withoutRoom { connection ->
            connection.createSealedRowGuards(22)
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL(
                "INSERT INTO agenda_task (uuid, spaceId, dateIso, weekIso, title, done, priority, position, updatedAt, boardStatus, dueDateIso, completedAt) " +
                    "VALUES ('board-v22', 1, NULL, NULL, 'Carte identité', 0, 1, 0, 500, 'TODO', '2026-12-20', NULL)"
            )
        }

        val database = openDatabase()
        val existing = database.agendaDao().taskByUuid("board-v22")
        assertEquals("Carte identité", existing?.title)
        assertEquals("TODO", existing?.boardStatus)
        assertEquals(null, existing?.subtasksJson)

        val encoded = com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtask("s1", "Photos", done = true),
                com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtask("s2", "Timbre", done = false),
            )
        )
        database.agendaDao().upsertTask(existing!!.copy(subtasksJson = encoded, updatedAt = 600L))
        val updated = database.agendaDao().taskByUuid("board-v22")
        val decoded = com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec.decode(updated?.subtasksJson)
        assertEquals(2, decoded.size)
        assertEquals(50, com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec.completionPercent(decoded))
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    // Day and week tasks become board tasks: none is lost, and a date stays as the due date
    @Test
    fun aVersion28DatabaseMigratesToVersion29TurningDayAndWeekTasksIntoBoardTasks() = runTest {
        writeDatabaseFromSchema(28)
        withoutRoom { connection ->
            connection.createSealedRowGuards(28)
            fun task(uuid: String, dateIso: String, weekIso: String, done: Int, boardStatus: String, dueDateIso: String) {
                connection.execSQL(
                    "INSERT INTO agenda_task (uuid, spaceId, dateIso, weekIso, title, done, priority, position, updatedAt, " +
                        "boardStatus, dueDateIso, subtasksJson, linkedTaskUuid, remindersEnabled) " +
                        "VALUES ('$uuid', 1, $dateIso, $weekIso, 'title $uuid', $done, 1, 0, 500, $boardStatus, $dueDateIso, 'steps', 'other', 1)"
                )
            }
            task("day", "'2026-12-10'", "'2026-W50'", 0, "NULL", "NULL")
            task("week", "NULL", "'2026-W50'", 1, "NULL", "NULL")
            task("due", "'2026-12-10'", "NULL", 0, "'DOING'", "'2026-12-20'")
            task("board", "NULL", "NULL", 0, "'DOING'", "NULL")
        }

        val database = openDatabase()
        database.agendaDao().taskByUuid("day")
        database.close()

        withoutRoom { connection ->
            assertEquals(
                listOf(
                    listOf("board", "title board", "0", "DOING", null, null, null, "steps", "other", "1", "500"),
                    listOf("day", "title day", "0", "TODO", "2026-12-10", null, null, "steps", "other", "1", "500"),
                    listOf("due", "title due", "0", "DOING", "2026-12-20", null, null, "steps", "other", "1", "500"),
                    listOf("week", "title week", "1", "DONE", null, null, null, "steps", "other", "1", "500"),
                ),
                connection.readRows(
                    "SELECT uuid, title, done, boardStatus, dueDateIso, dateIso, weekIso, subtasksJson, linkedTaskUuid, " +
                        "remindersEnabled, updatedAt FROM agenda_task ORDER BY uuid"
                ),
            )
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion14DatabaseMigratesToVersion15PreservingNotesAndDefaultingMediaStorage() = runTest {
        writeDatabaseFromSchema(14)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box14', 'Coral', 100, 'c14', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder14', 100, 'f14', 10, 0, 1, 1)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'Note14', 'kept v14', 10, 100, 'n14', 0, 0)")
            connection.execSQL("INSERT INTO noteSync (uuid, fileId, revision, title, content, folderUuid, deleted, version) VALUES ('n14', 'df14', 'r1', 'Note14', 'kept v14', 'f14', 0, 'v1')")
        }

        val database = openDatabase()
        val note = database.noteDao().getNoteById(1).first()
        assertEquals("Note14", note?.title)
        assertEquals("kept v14", note?.content)
        assertEquals("LOCAL", note?.mediaStorage)
        val syncRow = database.driveDao().noteSyncRow("n14")
        assertEquals("LOCAL", syncRow?.mediaStorage)
        database.close()

        withoutRoom { it.assertAtCurrentSchema() }
    }

    @Test
    fun aVersion15DatabaseMigratesToVersion16PreservingDataAndAddingDriveCache() = runTest {
        writeDatabaseFromSchema(15)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box15', 'Coral', 100, 'c15', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder15', 100, 'f15', 10, 0, 1, 1)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, mediaStorage) VALUES (1, 1, 'Note15', 'kept v15', 10, 100, 'n15', 0, 0, 'ONLINE_ONLY')")
            connection.execSQL("INSERT INTO driveAccountRoot (accountKey, rootFolderId) VALUES ('', 'root-15')")
        }

        val database = openDatabase()
        val note = database.noteDao().getNoteById(1).first()
        assertEquals("Note15", note?.title)
        assertEquals("kept v15", note?.content)
        val root = database.driveDao().accountRoot("")
        assertEquals("root-15", root?.rootFolderId)
        assertEquals(null, root?.changePageToken)
        assertEquals(0L, root?.lastFullSyncMillis)
        assertEquals(false, root?.attachmentsCacheSeeded)
        assertEquals(null, root?.accountEmail)
        assertEquals(emptyList(), database.driveDao().remoteFiles(""))
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion17DatabaseMigratesToVersion18AddingRemoteUuidAndCleaningStaleFolderSpaceIds() = runTest {
        writeDatabaseFromSchema(17)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (1, 'SpaceA', '$DEFAULT_SPACE_UUID', 10, 100, 0)")
            connection.execSQL("INSERT INTO space (id, name, uuid, creationInstant, updatedInstant, position) VALUES (2, 'SpaceB', 'u-space-b', 10, 100, 1)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box', 'Coral', 100, 'c17', 10, 0, 0, 2)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'InContainer', 100, 'f-in', 10, 0, 1, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (2, 'RootFolder', 100, 'f-root', 10, 0, NULL, 1)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'SafeNote', 'body', 10, 100, 'n17', 0, 0)")
        }

        val database = openDatabase()
        val space = database.spaceDao().spaceById(1)
        assertEquals(null, space?.remoteUuid)
        val folders = database.folderDao().getAllFoldersFlow().first().sortedBy { it.id }
        assertEquals(null, folders[0].spaceId, "Folder inside container must have spaceId cleared to NULL")
        assertEquals(1L, folders[1].spaceId, "Root folder must preserve its spaceId")
        database.spaceDao().hardDeleteSpaceData(1)
        assertEquals("SafeNote", database.noteDao().getNoteById(1).first()?.title)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion10DatabaseMigratesContainersFoldersNotesAndDriveSyncToSpace1() = runTest {
        writeDatabaseFromSchema(10)
        withoutRoom { connection ->
            connection.createSealedRowGuards(10)
            connection.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, appVersionCode, textScale, language) VALUES (1, 0, 1, 1, 0, 0, 1.0, 'French')"
            )
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted) VALUES (1, 'PlainBox', 'Grey', 100, 'c-plain', 10, 0, 0)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted) VALUES (2, 'Vault', 'Blue', 200, 'c-vault', 20, 1, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, sealedHead) VALUES (1, 'RootFolder', 100, 'f-root', 10, 0, NULL, NULL)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, sealedHead) VALUES (2, '', 0, 'f-vault', 0, 0, 2, X'0102')")
            connection.execSQL(
                "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, containerId) " +
                    "VALUES (1, 1, 'PlainNote', 'hello', 10, 100, 'n-plain', 0, 0, NULL)"
            )
            connection.execSQL(
                "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, containerId, sealedHead, sealedBody) " +
                    "VALUES (2, 2, '', '', 0, 0, 'n-vault', 0, 0, 2, X'0102', X'0304')"
            )
            connection.execSQL("INSERT INTO driveState (id, rootFolderId) VALUES (1, 'root-id')")
            connection.execSQL("INSERT INTO noteSync (uuid, fileId, revision, title, content, folderUuid, deleted, version) VALUES ('n-plain', 'nf', 'r1', 'PlainNote', 'hello', 'f-root', 0, 'v1')")
            connection.execSQL("INSERT INTO folderSync (uuid, fileId, name, deleted, containerUuid) VALUES ('f-root', 'ff', 'RootFolder', 0, NULL)")
            connection.execSQL("INSERT INTO containerSync (uuid, fileId, name, color, deleted) VALUES ('c-plain', 'cf', 'PlainBox', 'Grey', 0)")
        }

        val database = openDatabase()
        val spaces = database.spaceDao().getAllSpacesFlow().first()
        assertEquals(1, spaces.size)
        val defaultSpace = spaces.single()
        assertEquals(1L, defaultSpace.id)
        assertEquals("Personnel", defaultSpace.name)
        assertEquals(DEFAULT_SPACE_UUID, defaultSpace.uuid)

        val containers = database.containerDao().getAllContainersFlow().first()
        assertEquals(listOf(1L, 1L), containers.map { it.spaceId })

        val folders = database.folderDao().getAllFoldersFlow().first().sortedBy { it.id }
        assertEquals(1L, folders[0].spaceId)
        assertEquals(null, folders[1].spaceId)
        assertEquals(listOf(1, 2).map { it.toByte() }, folders[1].sealedHead?.toList())

        assertEquals("root-id", database.driveDao().rootFolderId(""))
        val folderSync = database.driveDao().folderSyncRows("").single()
        assertEquals(DEFAULT_SPACE_UUID, folderSync.spaceUuid)
        val containerSync = database.driveDao().containerSyncRows("").single()
        assertEquals(DEFAULT_SPACE_UUID, containerSync.spaceUuid)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
            assertEquals(
                listOf(
                    "plainSemanticInsert",
                    "plainSemanticUpdate",
                    "sealedFolderInsert",
                    "sealedFolderUpdate",
                    "sealedKeychainInsert",
                    "sealedKeychainUpdate",
                    "sealedNoteInsert",
                    "sealedNoteUpdate",
                    "sealedSemanticInsert",
                    "sealedSemanticUpdate",
                ),
                connection.readRows("SELECT name FROM sqlite_master WHERE type = 'trigger' ORDER BY name").map { it.single() },
            )
        }
    }

    // The file the version before the encrypted containers left behind, schema 7, as the owner's
    // devices hold it: notes, his settings, Drive's state and its sync rows. All of it was test data
    // (the owner, 12 November 2026): it opens empty at version 10 (lot K5 and its review, the encrypted containers on Drive), the settings start as on a new
    // install, and Drive, which no longer knows its folder, matches every note again by its uuid as
    // on a first sync, so that the notes come back from Drive
    @Test
    fun aVersion7DatabaseOpensEmptyItsSettingsAndDriveStateWithIt() = runTest {
        writeDatabaseFromSchema(7)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position) VALUES (1, 'Box', 'Grey', 0, 'c', 0, 0)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId) VALUES (1, 'Kept', 0, 'f', 0, 0, 1)")
            connection.execSQL(
                "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) " +
                    "VALUES (1, 1, 'Kept', 'its text', 0, 0, 'n', 0, 0)"
            )
            connection.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, appVersionCode, textScale) VALUES (1, 0, 1, 1, 0, 0, 1.25)"
            )
            connection.execSQL("INSERT INTO driveState (id, rootFolderId) VALUES (1, 'root')")
            connection.execSQL("INSERT INTO noteSync (uuid, fileId, revision, title, content, folderUuid, deleted) VALUES ('n', 'file', 'r', 'Kept', 'its text', 'f', 0)")
        }

        val database = openDatabase()
        assertEquals(emptyList(), database.containerDao().getAllContainersFlow().first())
        assertEquals(emptyList(), database.folderDao().getAllFoldersFlow().first())
        assertEquals(null, database.noteDao().getNoteById(1).first())
        assertEquals(null, database.userPreferencesDao().readUserPreferences())
        assertEquals(null, database.driveDao().rootFolderId())
        assertEquals(emptyList(), database.driveDao().noteSyncRows())
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
            assertEquals(emptyList(), connection.readRows("SELECT title, content FROM note"))
            assertEquals(0, connection.readLong("SELECT COUNT(*) FROM containerKey"))
        }
    }

    private suspend fun writeDatabaseWithOneFolder() {
        val database = openDatabase()
        database.folderDao().upsert(FolderEntity(name = "Kept"))
        database.close()
    }

    private suspend fun assertOpeningFailsAndKeepsTheFolder(expectedMessage: String) {
        val database = openDatabase()
        val error = assertFailsWith<IllegalStateException> {
            database.folderDao().getAllFoldersFlow().first()
        }
        assertContains(error.message.orEmpty(), expectedMessage)
        database.close()
        assertEquals(1, withoutRoom { it.readLong("SELECT COUNT(*) FROM folder") })
    }

    @Test
    fun aVersion29DatabaseMigratesTo30WithComicReadingStateTable() = runTest {
        writeDatabaseFromSchema(29)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, uuid, name, position, creationInstant, updatedInstant) VALUES (1, 's1', 'Main', 0, 0, 0)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, spaceId) VALUES (1, 'BD', 0, 'f1', 0, 0, 1)")
            connection.execSQL(
                "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) " +
                    "VALUES (1, 1, 'Albums', '![Tome 1](album1.cbz)', 0, 0, 'n1', 0, 0)"
            )
        }

        val database = openDatabase()
        val kept = database.noteDao().getNoteById(1).first()
        assertEquals("Albums", kept?.title)
        assertEquals("![Tome 1](album1.cbz)", kept?.content)

        val comicDao = database.comicReadingStateDao()
        comicDao.upsert(
            ComicReadingStateEntity(
                storedName = "album1.cbz",
                currentPage = 12,
                pageCount = 48,
                isRead = false,
                lastReadAt = 123456L,
                bookmarksJson = "[3,12]",
                isComicPdf = false,
                seriesOverride = "Tintin",
                updatedAt = 123456L,
            ),
        )
        val loaded = comicDao.getByStoredName("album1.cbz")
        assertEquals(12, loaded?.currentPage)
        assertEquals(48, loaded?.pageCount)
        assertEquals("Tintin", loaded?.seriesOverride)
        assertEquals("[3,12]", loaded?.bookmarksJson)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion30DatabaseMigratesTo31PreservingComicStatesAndAddingFavoritesAndMetadata() = runTest {
        writeDatabaseFromSchema(30)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, uuid, name, position, creationInstant, updatedInstant) VALUES (1, 's1', 'Main', 0, 0, 0)")
            connection.execSQL(
                "INSERT INTO comic_reading_state (storedName, currentPage, pageCount, isRead, lastReadAt, bookmarksJson, isComicPdf, titleOverride, seriesOverride, updatedAt) " +
                    "VALUES ('blacksad01.cbz', 18, 48, 0, 5000, '[5,18]', 0, 'Quelque part entre les ombres', 'Blacksad', 5000)"
            )
        }

        val database = openDatabase()
        val comicDao = database.comicReadingStateDao()
        val existing = comicDao.getByStoredName("blacksad01.cbz")!!
        assertEquals(18, existing.currentPage)
        assertEquals("Blacksad", existing.seriesOverride)
        assertEquals(false, existing.isFavorite)
        assertEquals(null, existing.writerOverride)

        comicDao.upsert(
            existing.copy(
                isFavorite = true,
                writerOverride = "Juan Díaz Canales",
                pencillerOverride = "Juanjo Guarnido",
                publisherOverride = "Dargaud",
                yearOverride = 2000,
                genreOverride = "Polar",
                summaryOverride = "John Blacksad enquête sur le meurtre de Natalia Wilford.",
            ),
        )
        val updated = comicDao.getByStoredName("blacksad01.cbz")!!
        assertEquals(true, updated.isFavorite)
        assertEquals("Juan Díaz Canales", updated.writerOverride)
        assertEquals("Juanjo Guarnido", updated.pencillerOverride)
        assertEquals("Dargaud", updated.publisherOverride)
        assertEquals(2000, updated.yearOverride)
        assertEquals("Polar", updated.genreOverride)
        assertEquals("John Blacksad enquête sur le meurtre de Natalia Wilford.", updated.summaryOverride)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion31DatabaseMigratesTo32PreservingDataAndAddingExplorerOrderSync() = runTest {
        writeDatabaseFromSchema(31)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, uuid, name, position, creationInstant, updatedInstant) VALUES (1, 's1', 'Main', 0, 0, 0)")
            connection.execSQL("INSERT INTO container (id, uuid, name, color, position, creationInstant, updatedInstant, spaceId) VALUES (1, 'c1', 'Work', 'Grey', 0, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, uuid, name, position, creationInstant, updatedInstant, containerId) VALUES (1, 'f1', 'Notes', 0, 0, 0, 1)")
            connection.execSQL(
                "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) " +
                    "VALUES (1, 1, 'Hello', 'World', 0, 0, 'n1', 0, 0)"
            )
        }

        val database = openDatabase()
        val kept = database.noteDao().getNoteById(1).first()
        assertEquals("Hello", kept?.title)
        assertEquals("World", kept?.content)

        val driveDao = database.driveDao()
        assertEquals(null, driveDao.explorerOrderSync(""))
        driveDao.upsertExplorerOrderSync(
            ExplorerOrderSyncEntity(
                accountKey = "",
                fileId = "order-file-1",
                revision = "rev-1",
                snapshotJson = """{"version":1,"spaces":["s1","s2"]}""",
            )
        )
        val stored = driveDao.explorerOrderSync("")
        assertEquals("order-file-1", stored?.fileId)
        assertEquals("rev-1", stored?.revision)
        assertEquals("""{"version":1,"spaces":["s1","s2"]}""", stored?.snapshotJson)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aVersion32DatabaseMigratesTo33PreservingDataAndAddingComicReadingActivity() = runTest {
        writeDatabaseFromSchema(32)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO space (id, uuid, name, position, creationInstant, updatedInstant) VALUES (1, 's1', 'Main', 0, 0, 0)")
            connection.execSQL("INSERT INTO container (id, uuid, name, color, position, creationInstant, updatedInstant, spaceId) VALUES (1, 'c1', 'Work', 'Grey', 0, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, uuid, name, position, creationInstant, updatedInstant, containerId) VALUES (1, 'f1', 'Notes', 0, 0, 0, 1)")
            connection.execSQL(
                "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) " +
                    "VALUES (1, 1, 'Hello', 'World', 0, 0, 'n1', 0, 0)"
            )
            connection.execSQL(
                "INSERT INTO comic_reading_state (storedName, currentPage, pageCount, isRead, lastReadAt, bookmarksJson, isComicPdf, isFavorite, updatedAt) " +
                    "VALUES ('thorgal01.cbz', 12, 48, 0, 5000, '[]', 0, 0, 5000)"
            )
        }

        val database = openDatabase()
        assertEquals("Hello", database.noteDao().getNoteById(1).first()?.title)
        assertEquals(12, database.comicReadingStateDao().getByStoredName("thorgal01.cbz")?.currentPage)

        val activityDao = database.comicReadingActivityDao()
        assertEquals(emptyList(), activityDao.getAll())
        activityDao.upsert(
            ComicReadingActivityEntity(
                dateIso = "2027-01-02",
                deviceId = "mac-1",
                pagesRead = 34,
                volumesFinished = 1,
                updatedAt = 12_345L,
            ),
        )
        val stored = activityDao.getForDayAndDevice("2027-01-02", "mac-1")
        assertEquals(34, stored?.pagesRead)
        assertEquals(1, stored?.volumesFinished)
        database.close()

        withoutRoom { connection ->
            connection.assertAtCurrentSchema()
        }
    }

    @Test
    fun aDatabaseOfANewerAppFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("PRAGMA user_version = ${currentVersion + 1}") }

        assertOpeningFailsAndKeepsTheFolder("A migration from ${currentVersion + 1} to $currentVersion was required")
    }

    @Test
    fun aSchemaChangedWithoutAVersionBumpFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("UPDATE room_master_table SET identity_hash = 'changed'") }

        assertOpeningFailsAndKeepsTheFolder("Room cannot verify the data integrity")
    }
}
