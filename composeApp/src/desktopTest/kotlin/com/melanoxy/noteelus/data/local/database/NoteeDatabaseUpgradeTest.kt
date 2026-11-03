package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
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
        assertEquals(2, withoutRoom { it.readLong("PRAGMA user_version") })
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
        withoutRoom { it.execSQL("PRAGMA user_version = 3") }

        assertOpeningFailsAndKeepsTheFolder("A migration from 3 to 2 was required")
    }

    @Test
    fun aSchemaChangedWithoutAVersionBumpFailsInsteadOfBeingWiped() = runTest {
        writeDatabaseWithOneFolder()
        withoutRoom { it.execSQL("UPDATE room_master_table SET identity_hash = 'changed'") }

        assertOpeningFailsAndKeepsTheFolder("Room cannot verify the data integrity")
    }
}
