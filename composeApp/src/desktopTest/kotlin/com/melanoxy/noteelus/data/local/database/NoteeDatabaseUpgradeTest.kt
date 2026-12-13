package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.di.buildNoteeDatabase
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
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

    // The file an install of that version left behind, built from its committed schema
    private fun writeDatabaseFromSchema(version: Int) {
        val schema = File("schemas/${NoteeDatabase::class.qualifiedName}/$version.json").readText()
        val database = Json.parseToJsonElement(schema).jsonObject.getValue("database").jsonObject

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
            assertEquals(23, withoutRoom { it.readLong("PRAGMA user_version") })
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
    fun aFreshInstallIsVersion12AsExported() = runTest {
        writeDatabaseWithOneFolder()

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
            // The guard of encrypted containers comes with the file, not with Room's schema
            assertEquals(
                listOf(
                    "sealedFolderInsert",
                    "sealedFolderUpdate",
                    "sealedKeychainInsert",
                    "sealedKeychainUpdate",
                    "sealedNoteInsert",
                    "sealedNoteUpdate",
                ),
                connection.readRows("SELECT name FROM sqlite_master WHERE type = 'trigger' ORDER BY name").map { it.single() },
            )
        }
    }

    @Test
    fun aVersion11DatabaseMigratesToVersion12PreservingData() = runTest {
        writeDatabaseFromSchema(11)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.filterNot { it.contains("isKeychain") }.forEach { connection.execSQL(it) }
            connection.execSQL("INSERT INTO space (id, name, uuid, position, creationInstant, updatedInstant) VALUES (1, 'Personnel', '$DEFAULT_SPACE_UUID', 0, 10, 100)")
            connection.execSQL("INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) VALUES (1, 'Box11', 'Coral', 100, 'c11', 10, 0, 0, 1)")
            connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId, spaceId) VALUES (1, 'Folder11', 100, 'f11', 10, 0, 1, 1)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) VALUES (1, 1, 'Note11', 'kept body', 10, 100, 'n11', 0, 0)")
        }

        val database = openDatabase()
        assertEquals("Note11", database.noteDao().getNoteById(1).first()?.title)
        assertEquals("kept body", database.noteDao().getNoteById(1).first()?.content)
        database.sharedDriveDao().upsertSharedOut(
            com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity(
                accountKey = "",
                itemKind = com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE,
                itemUuid = "n11",
                driveFileId = "df11",
                manifestFileId = "mf11",
                shareUrl = "https://drive.google.com/file/d/mf11/view?usp=sharing",
                sharedAtMillis = 500L,
            )
        )
        assertEquals("mf11", database.sharedDriveDao().allSharedOut().single().manifestFileId)
        database.close()

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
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

        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
        }
    }

    @Test
    fun aVersion18DatabaseMigratesToVersion19PreservingDataAndCreatingAgendaTables() = runTest {
        writeDatabaseFromSchema(18)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.forEach { connection.execSQL(it) }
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
            com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity(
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

        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
        }
    }

    @Test
    fun aVersion19DatabaseMigratesToVersion20PreservingPinnedNotesAndAddingDateIso() = runTest {
        writeDatabaseFromSchema(19)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.forEach { connection.execSQL(it) }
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

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
        }
    }

    @Test
    fun aVersion20DatabaseMigratesToVersion21PreservingEventsAndAddingRecurrenceRule() = runTest {
        writeDatabaseFromSchema(20)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.forEach { connection.execSQL(it) }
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

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
        }
    }

    @Test
    fun aVersion21DatabaseMigratesToVersion22PreservingAgendaTasksAndNormalizingBoardStatus() = runTest {
        writeDatabaseFromSchema(21)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.forEach { connection.execSQL(it) }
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
        assertEquals(null, dayOnly?.boardStatus)
        assertEquals(null, dayOnly?.dueDateIso)
        database.close()

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
        }
    }

    @Test
    fun aVersion22DatabaseMigratesToVersion23AddingSubtasksJson() = runTest {
        writeDatabaseFromSchema(22)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.forEach { connection.execSQL(it) }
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

        val encoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s1", "Photos", done = true),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask("s2", "Timbre", done = false),
            )
        )
        database.agendaDao().upsertTask(existing!!.copy(subtasksJson = encoded, updatedAt = 600L))
        val updated = database.agendaDao().taskByUuid("board-v22")
        val decoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.decode(updated?.subtasksJson)
        assertEquals(2, decoded.size)
        assertEquals(50, com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.completionPercent(decoded))
        database.close()

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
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

        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
        }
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

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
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

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
        }
    }

    @Test
    fun aVersion10DatabaseMigratesContainersFoldersNotesAndDriveSyncToSpace1() = runTest {
        writeDatabaseFromSchema(10)
        withoutRoom { connection ->
            SEALED_ROW_TRIGGERS.filterNot { it.contains("isKeychain") }.forEach { connection.execSQL(it) }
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

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/23.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(23, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
            assertEquals(
                listOf(
                    "sealedFolderInsert",
                    "sealedFolderUpdate",
                    "sealedKeychainInsert",
                    "sealedKeychainUpdate",
                    "sealedNoteInsert",
                    "sealedNoteUpdate",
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
            assertEquals(23, connection.readLong("PRAGMA user_version"))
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
    fun aDatabaseOfANewerAppFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("PRAGMA user_version = 24") }

        assertOpeningFailsAndKeepsTheFolder("A migration from 24 to 23 was required")
    }

    @Test
    fun aSchemaChangedWithoutAVersionBumpFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("UPDATE room_master_table SET identity_hash = 'changed'") }

        assertOpeningFailsAndKeepsTheFolder("Room cannot verify the data integrity")
    }
}
