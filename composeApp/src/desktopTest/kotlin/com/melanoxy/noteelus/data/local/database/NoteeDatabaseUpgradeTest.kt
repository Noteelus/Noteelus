package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.keptDesktopLayout
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.keptLayoutMode
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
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

    // Every version before the containers held test data only: each starts empty, and keeps what
    // is written into it from then on
    @Test
    fun everyOlderDatabaseStartsEmptyAtVersion7AndKeepsWorking() = runTest {
        for (version in 1..6) {
            directory.listFiles()?.forEach { it.delete() }
            writeDatabaseFromSchema(version)
            if (version == 6) {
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
            assertEquals(7, withoutRoom { it.readLong("PRAGMA user_version") })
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
    fun aFreshInstallIsVersion7AsExported() = runTest {
        writeDatabaseWithOneFolder()

        val exported = File("schemas/${NoteeDatabase::class.qualifiedName}/7.json").readText()
        val identityHash = Json.parseToJsonElement(exported).jsonObject.getValue("database").jsonObject
            .getValue("identityHash").jsonPrimitive.content
        withoutRoom { connection ->
            assertEquals(7, connection.readLong("PRAGMA user_version"))
            assertEquals(listOf(listOf(identityHash)), connection.readRows("SELECT identity_hash FROM room_master_table"))
        }
    }

    // The file the version before the kept layout left behind (commit 7a1a227a): schema 7, which
    // this version did not change, with the setting « Ouverture d'une note » as the 0 or 1 of a
    // Boolean in its column and nothing in uniqueId. It opens as it is: nothing is wiped, 1 is
    // Minimal and 0 Avancé, the other settings are read, and the layout is written in those two
    // columns under the same version and the same identity hash
    @Test
    fun theDatabaseOfTheVersionBeforeTheKeptLayoutKeepsItsNotesAndItsChoice() = runTest {
        for ((stored, mode) in listOf(1 to LayoutMode.Minimal, 0 to LayoutMode.Advanced)) {
            directory.listFiles()?.forEach { it.delete() }
            writeDatabaseFromSchema(7)
            withoutRoom { connection ->
                connection.execSQL("INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position) VALUES (1, 'Kept', 0, 'f', 0, 0)")
                connection.execSQL(
                    "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite) " +
                        "VALUES (1, 1, 'Kept', 'its text', 0, 0, 'n', 0, 0)"
                )
                connection.execSQL(
                    "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                        "grantRecordingPermissionTimeAsked, appVersionCode, textScale) VALUES (1, 0, $stored, 1, 0, 0, 1.25)"
                )
            }
            val hash = withoutRoom { it.readRows("SELECT identity_hash FROM room_master_table") }

            val database = openDatabase()
            val preferences = database.userPreferencesDao().readUserPreferences()!!
            assertEquals(mode, preferences.keptLayoutMode, "the setting stored as $stored")
            assertEquals(DesktopLayout(), preferences.keptDesktopLayout)
            assertEquals(1.25f, preferences.textScale)
            assertEquals(listOf("Kept"), database.folderDao().getAllFoldersFlow().first().map { it.name })
            assertEquals("its text", database.noteDao().getNoteById(1).first()?.content)
            val layout = DesktopLayout(isExplorerOpen = true)
            database.userPreferencesDao().update { it.copy(layoutMode = LayoutMode.Rendered.stored, desktopLayout = layout.encode()) }
            database.close()

            withoutRoom { connection ->
                assertEquals(7, connection.readLong("PRAGMA user_version"))
                assertEquals(hash, connection.readRows("SELECT identity_hash FROM room_master_table"))
                assertEquals(
                    listOf(listOf("1", "2", layout.encode(), "1.25")),
                    connection.readRows("SELECT id, isEditorStartInMinimalistMode, uniqueId, textScale FROM userPreferences"),
                )
                assertEquals(listOf(listOf("Kept", "its text")), connection.readRows("SELECT title, content FROM note"))
            }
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
