package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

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

    @Test
    fun aVersion1DatabaseIsWipedOnceAndKeepsWorking() = runTest {
        writeDatabaseFromSchema(version = 1)
        withoutRoom { connection ->
            connection.execSQL("INSERT INTO folder (id, name, color, updatedInstant) VALUES (1, 'Old', 0, 0)")
            connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant) VALUES (1, 1, 'Old', '', 0, 0)")
            connection.execSQL("INSERT INTO hook (id, noteId, name, position, updatedInstant) VALUES (1, 1, 'Old', '', 0)")
        }

        val wiped = openDatabase()
        assertEquals(emptyList(), wiped.folderDao().getAllFoldersFlow().first())
        val folderId = wiped.folderDao().upsert(FolderEntity(name = "New"))
        wiped.noteDao().upsert(NoteEntity(folderId = folderId, title = "New", content = ""))
        wiped.close()

        val reopened = openDatabase()
        assertEquals(listOf("New"), reopened.folderDao().getAllFoldersFlow().first().map { it.name })
        assertEquals(1, reopened.noteDao().getNotesAssociatedWithAFolderFlow(folderId).first().size)
        reopened.close()
        assertEquals(7, withoutRoom { it.readLong("PRAGMA user_version") })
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

    private fun SQLiteConnection.hasTable(name: String): Boolean {
        return readLong("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = '$name'") == 1L
    }

    @Test
    fun aVersion2DatabaseKeepsEveryFolderAndNote() = runTest {
        writeDatabaseFromSchema(version = 2)
        withoutRoom { connection ->
            listOf(
                "(1, 'Work', 0, 5000, 'folder-1', NULL)",
                "(2, 'Home', 0, 9000, 'folder-2', NULL)",
                "(3, 'Gone', 0, 7000, 'folder-3', 7000)",
                "(4, 'Empty', 0, 2000, 'folder-4', NULL)",
            ).forEach { connection.execSQL("INSERT INTO folder (id, name, color, updatedInstant, uuid, deletedAt) VALUES $it") }
            listOf(
                "(1, 1, 'First', 'One line', 3000, 4000, 'note-1', NULL)",
                "(2, 2, 'Second', '# Title' || char(10) || '- [x] done', 6000, 8000, 'note-2', NULL)",
                "(3, 1, 'Third', 'Line', 3500, 4500, 'note-3', NULL)",
                "(4, 1, 'Deleted', 'Old', 3200, 4200, 'note-4', 4200)",
                "(5, 3, 'In gone', 'Text', 6500, 7000, 'note-5', 7000)",
            ).forEach { connection.execSQL("INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, deletedAt) VALUES $it") }
            connection.execSQL("INSERT INTO hook (id, noteId, name, position, updatedInstant) VALUES (1, 1, 'Anchor', '0', 0)")
            connection.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, platform, appVersionName, appVersionCode, uniqueId) " +
                    "VALUES (1, 1, 1, 0, 2, NULL, '1.0', 3, 'device')"
            )
        }

        val database = openDatabase()
        assertEquals(listOf("Work", "Home", "Empty"), database.folderDao().getAllFoldersFlow().first().map { it.name })
        assertEquals(listOf("First", "Third"), database.noteDao().getNotesAssociatedWithAFolderFlow(1).first().map { it.title })
        val preferences = assertNotNull(database.userPreferencesDao().getUserPreferences().first())
        database.close()

        withoutRoom { connection ->
            // A folder's creation is no later than its oldest note, nor than its last change
            assertEquals(
                listOf(
                    listOf("1", "Work", "5000", "folder-1", null, "3000", "0"),
                    listOf("2", "Home", "9000", "folder-2", null, "6000", "1"),
                    listOf("3", "Gone", "7000", "folder-3", "7000", "6500", "2"),
                    listOf("4", "Empty", "2000", "folder-4", null, "2000", "3"),
                ),
                connection.readRows("SELECT id, name, updatedInstant, uuid, deletedAt, creationInstant, position FROM folder ORDER BY id"),
            )
            // The order of today, the order of creation, becomes the manual order
            assertEquals(
                listOf(
                    listOf("1", "1", "First", "One line", "3000", "4000", "note-1", null, "0", "0"),
                    listOf("2", "2", "Second", "# Title\n- [x] done", "6000", "8000", "note-2", null, "0", "0"),
                    listOf("3", "1", "Third", "Line", "3500", "4500", "note-3", null, "1", "0"),
                    listOf("4", "1", "Deleted", "Old", "3200", "4200", "note-4", "4200", "2", "0"),
                    listOf("5", "3", "In gone", "Text", "6500", "7000", "note-5", "7000", "0", "0"),
                ),
                connection.readRows(
                    "SELECT id, folderId, title, content, creationInstant, updatedInstant, uuid, deletedAt, position, isFavorite FROM note ORDER BY id"
                ),
            )
            assertFalse(connection.hasTable("hook"))
            assertEquals(7, connection.readLong("PRAGMA user_version"))
        }

        assertEquals(
            UserPreferencesEntity(
                id = 1,
                noteeIsAlwaysOnTop = true,
                isEditorStartInMinimalistMode = true,
                isEditorShowLineNumber = false,
                grantRecordingPermissionTimeAsked = 2,
                appVersionName = "1.0",
                appVersionCode = 3,
                uniqueId = "device",
                sortMode = SortMode.Manual,
                reopenLastNoteAtLaunch = true,
                lastOpenNoteId = null,
                textScale = 1.0f,
            ),
            preferences,
        )
    }

    // The thirteen columns of version 5, as a migrated row holds them: the app as it was
    private val VERSION_5_DEFAULTS = listOf("Light", "Graphite", "Coral", "System", "0", "Mono", "1.0", "0", "0", null, null, "0", "")

    // The column of version 7, Défilement synchronisé, on
    private val VERSION_7_DEFAULTS = listOf("1")

    // Every row of every table, as the table holds it
    private fun SQLiteConnection.readAllRows(): Map<String, List<List<String?>>> {
        return listOf("folder", "note", "userPreferences", "documentFile").associateWith { readRows("SELECT * FROM $it ORDER BY id") }
    }

    @Test
    fun aVersion3DatabaseKeepsEveryRowAndGetsTheTextScaleAtItsDefault() = runTest {
        writeDatabaseFromSchema(version = 3)
        val before = withoutRoom { connection ->
            listOf(
                "(1, 'Work', 5000, 'folder-1', NULL, 3000, 1)",
                "(2, 'Home', 9000, 'folder-2', NULL, 6000, 0)",
                "(3, 'Gone', 7000, 'folder-3', 7000, 6500, 2)",
            ).forEach { connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, deletedAt, creationInstant, position) VALUES $it") }
            listOf(
                "(1, 1, 'First', 'One line', 3000, 4000, 'note-1', NULL, 1, 1)",
                "(2, 2, 'Second', '# Title' || char(10) || '- [x] done', 6000, 8000, 'note-2', NULL, 0, 0)",
                "(3, 1, 'Third', 'Line', 3500, 4500, 'note-3', NULL, 0, 0)",
                "(4, 1, 'Deleted', 'Old', 3200, 4200, 'note-4', 4200, 2, 1)",
                "(5, 3, 'In gone', 'Text', 6500, 7000, 'note-5', 7000, 0, 0)",
            ).forEach {
                connection.execSQL(
                    "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, deletedAt, position, isFavorite) VALUES $it"
                )
            }
            connection.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, platform, appVersionName, appVersionCode, uniqueId, sortMode, " +
                    "reopenLastNoteAtLaunch, lastOpenNoteId) VALUES (1, 1, 1, 0, 2, NULL, '1.0', 3, 'device', 'Date', 0, 5)"
            )
            connection.execSQL(
                "INSERT INTO documentFile (id, filePath, fileName, fileExtension, fileSize, fileDescription, uploadedInstant) " +
                    "VALUES (1, '/files/a.png', 'a', 'png', 1200, NULL, 2500)"
            )
            connection.readAllRows()
        }

        val database = openDatabase()
        assertEquals(listOf("Home", "Work"), database.folderDao().getAllFoldersFlow().first().map { it.name })
        assertEquals(listOf("Third", "First"), database.noteDao().getNotesAssociatedWithAFolderFlow(1).first().map { it.title })
        val preferences = assertNotNull(database.userPreferencesDao().getUserPreferences().first())
        database.close()

        withoutRoom { connection ->
            val after = connection.readAllRows()
            assertEquals(before - "userPreferences", after - "userPreferences")
            // The new column comes last, at 1: the text as it was
            assertEquals(before.getValue("userPreferences").map { it + "1.0" + VERSION_5_DEFAULTS + VERSION_7_DEFAULTS }, after.getValue("userPreferences"))
            assertEquals(7, connection.readLong("PRAGMA user_version"))
        }
        assertEquals(
            UserPreferencesEntity(
                id = 1,
                noteeIsAlwaysOnTop = true,
                isEditorStartInMinimalistMode = true,
                isEditorShowLineNumber = false,
                grantRecordingPermissionTimeAsked = 2,
                appVersionName = "1.0",
                appVersionCode = 3,
                uniqueId = "device",
                sortMode = SortMode.Date,
                reopenLastNoteAtLaunch = false,
                lastOpenNoteId = 5,
                textScale = 1.0f,
            ),
            preferences,
        )
    }

    @Test
    fun aVersion4DatabaseKeepsEveryRowAndGetsTheNewSettingsAtTheirDefaults() = runTest {
        writeDatabaseFromSchema(version = 4)
        val before = withoutRoom { connection ->
            listOf(
                "(1, 'Work', 5000, 'folder-1', NULL, 3000, 1)",
                "(2, 'Gone', 7000, 'folder-2', 7000, 6500, 0)",
            ).forEach { connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, deletedAt, creationInstant, position) VALUES $it") }
            listOf(
                "(1, 1, 'First', '# Title' || char(10) || '- [x] done', 3000, 4000, 'note-1', NULL, 0, 1)",
                "(2, 1, 'Trashed', 'Old', 3200, 4200, 'note-2', 4200, 1, 0)",
                "(3, 2, 'In gone', 'Text', 6500, 7000, 'note-3', 7000, 0, 0)",
            ).forEach {
                connection.execSQL(
                    "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, deletedAt, position, isFavorite) VALUES $it"
                )
            }
            connection.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, platform, appVersionName, appVersionCode, uniqueId, sortMode, " +
                    "reopenLastNoteAtLaunch, lastOpenNoteId, textScale) VALUES (1, 1, 0, 1, 0, NULL, '1.0', 3, 'device', 'Name', 1, 1, 1.25)"
            )
            connection.readAllRows()
        }

        val database = openDatabase()
        assertEquals(listOf("First"), database.noteDao().getNotesAssociatedWithAFolderFlow(1).first().map { it.title })
        val preferences = assertNotNull(database.userPreferencesDao().getUserPreferences().first())
        database.close()

        withoutRoom { connection ->
            val after = connection.readAllRows()
            assertEquals(before - "userPreferences", after - "userPreferences")
            // The thirteen new columns come last, each at the app as it was
            assertEquals(before.getValue("userPreferences").map { it + VERSION_5_DEFAULTS + VERSION_7_DEFAULTS }, after.getValue("userPreferences"))
            assertEquals(7, connection.readLong("PRAGMA user_version"))
        }
        // What the app reads: the old settings kept, the new ones at their defaults
        assertEquals(
            UserPreferencesEntity(
                id = 1,
                noteeIsAlwaysOnTop = true,
                isEditorShowLineNumber = true,
                appVersionName = "1.0",
                appVersionCode = 3,
                uniqueId = "device",
                sortMode = SortMode.Name,
                reopenLastNoteAtLaunch = true,
                lastOpenNoteId = 1,
                textScale = 1.25f,
            ),
            preferences,
        )
    }

    // Drive sync's tables come empty, and nothing else changes
    @Test
    fun aVersion5DatabaseKeepsEveryRowAndGetsEmptyDriveTables() = runTest {
        writeDatabaseFromSchema(version = 5)
        val before = withoutRoom { connection ->
            listOf(
                "(1, 'Work', 5000, 'folder-1', NULL, 3000, 0)",
                "(2, 'Gone', 7000, 'folder-2', 7000, 6500, 1)",
            ).forEach { connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, deletedAt, creationInstant, position) VALUES $it") }
            listOf(
                "(1, 1, 'First', '# Title' || char(10) || '- [x] done', 3000, 4000, 'note-1', NULL, 0, 1)",
                "(2, 2, 'In gone', 'Text', 6500, 7000, 'note-2', 7000, 0, 0)",
            ).forEach {
                connection.execSQL(
                    "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, deletedAt, position, isFavorite) VALUES $it"
                )
            }
            connection.readAllRows()
        }

        val database = openDatabase()
        assertEquals(listOf("First"), database.noteDao().getNotesAssociatedWithAFolderFlow(1).first().map { it.title })
        assertEquals(emptyList(), database.driveDao().noteSyncRows())
        assertEquals(emptyList(), database.driveDao().conflicts())
        assertEquals(null, database.driveDao().rootFolderId())
        database.close()

        withoutRoom { connection ->
            assertEquals(before, connection.readAllRows())
            listOf("noteSync", "folderSync", "driveConflict", "driveState").forEach {
                assertTrue(connection.hasTable(it))
                assertEquals(0, connection.readLong("SELECT COUNT(*) FROM $it"))
            }
            assertEquals(7, connection.readLong("PRAGMA user_version"))
        }
    }

    @Test
    fun aVersion6DatabaseKeepsItsSettingsAndTurnsTheScrollSyncOn() = runTest {
        writeDatabaseFromSchema(version = 6)
        withoutRoom { connection ->
            connection.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, platform, appVersionName, appVersionCode, uniqueId, sortMode, " +
                    "reopenLastNoteAtLaunch, lastOpenNoteId, textScale, typewriterMode) VALUES (1, 1, 0, 1, 0, NULL, '1.0', 3, 'device', 'Name', 1, 1, 1.25, 1)"
            )
        }

        val database = openDatabase()
        val preferences = assertNotNull(database.userPreferencesDao().getUserPreferences().first())
        database.close()

        assertEquals(true, preferences.typewriterMode)
        assertEquals(1.25f, preferences.textScale)
        assertEquals(true, preferences.scrollSync)
        assertEquals(7, withoutRoom { it.readLong("PRAGMA user_version") })
    }

    @Test
    fun aFreshInstallIsVersion7AsExported() = runTest {
        writeDatabaseWithOneFolder()

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/7.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(7, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
            assertFalse(connection.hasTable("hook"))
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
    fun aDatabaseWithNoMigrationFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("PRAGMA user_version = 8") }

        assertOpeningFailsAndKeepsTheFolder("A migration from 8 to 7 was required")
    }

    @Test
    fun aSchemaChangedWithoutAVersionBumpFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("UPDATE room_master_table SET identity_hash = 'changed'") }

        assertOpeningFailsAndKeepsTheFolder("Room cannot verify the data integrity")
    }
}
