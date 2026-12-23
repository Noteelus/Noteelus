package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.SecureDeleteDriver
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.di.buildNoteeDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SecureDeleteDriverConcurrencyTest {

    private fun querySingleInt(connection: androidx.sqlite.SQLiteConnection, sql: String): Long {
        connection.prepare(sql).use { stmt ->
            assertTrue(stmt.step(), "Expected row for $sql")
            return stmt.getLong(0)
        }
    }

    private fun querySingleText(connection: androidx.sqlite.SQLiteConnection, sql: String): String {
        connection.prepare(sql).use { stmt ->
            assertTrue(stmt.step(), "Expected row for $sql")
            return stmt.getText(0)
        }
    }

    @Test
    fun secureDeleteDriverSetsExpectedPragmasOnMemoryAndFileDatabases() {
        val tempDir = createTempDirectory("secure_delete_pragmas").toFile()
        try {
            val driver = SecureDeleteDriver(BundledSQLiteDriver())

            driver.open(":memory:").use { mem ->
                assertEquals(1L, querySingleInt(mem, "PRAGMA secure_delete"))
                assertEquals(0L, querySingleInt(mem, "PRAGMA busy_timeout"))
                assertEquals("memory", querySingleText(mem, "PRAGMA journal_mode").lowercase())
                assertEquals(1L, querySingleInt(mem, "PRAGMA synchronous"))
                assertEquals(2L, querySingleInt(mem, "PRAGMA temp_store"))
                assertEquals(-16384L, querySingleInt(mem, "PRAGMA cache_size"))
            }

            val dbFile = File(tempDir, "pragmas.db")
            driver.open(dbFile.path).use { fileConn ->
                assertEquals(1L, querySingleInt(fileConn, "PRAGMA secure_delete"))
                assertEquals(0L, querySingleInt(fileConn, "PRAGMA busy_timeout"))
                assertEquals(1L, querySingleInt(fileConn, "PRAGMA synchronous"))
                assertEquals(2L, querySingleInt(fileConn, "PRAGMA temp_store"))
                assertEquals(-16384L, querySingleInt(fileConn, "PRAGMA cache_size"))
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pooledConnectionsUnderConcurrentReadsAndWritesKeepSecureDeleteOnAndWalActive() = runBlocking<Unit> {
        val tempDir = createTempDirectory("secure_delete_pool").toFile()
        val dbFile = File(tempDir, "pooled.db")
        val db = Room.databaseBuilder<NoteeDatabase>(name = dbFile.path).buildNoteeDatabase()
        try {
            val folderId = db.folderDao().upsert(FolderEntity(name = "Concurrent"))
            val noteIds = (1..20).map { i ->
                db.noteDao().upsert(
                    NoteEntity(
                        folderId = folderId,
                        title = "Note $i",
                        content = "Initial payload $i " + "x".repeat(512),
                    )
                )
            }

            // Force concurrent reader + writer pool activity while verifying PRAGMA secure_delete = 1
            coroutineScope {
                val writers = (0 until 4).map { worker ->
                    async(Dispatchers.IO) {
                        repeat(10) { iter ->
                            val targetId = noteIds[(worker * 5 + iter) % noteIds.size]
                            db.noteDao().updateContentNote(
                                noteId = targetId,
                                content = "Updated $worker-$iter " + "y".repeat(256),
                                updatedInstant = 10_000L + worker * 100L + iter,
                            )
                            db.useWriterConnection { conn ->
                                val sd = conn.usePrepared("PRAGMA secure_delete") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val bt = conn.usePrepared("PRAGMA busy_timeout") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val jm = conn.usePrepared("PRAGMA journal_mode") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getText(0).lowercase()
                                }
                                val sync = conn.usePrepared("PRAGMA synchronous") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val tempStore = conn.usePrepared("PRAGMA temp_store") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val cacheSize = conn.usePrepared("PRAGMA cache_size") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                assertEquals(1L, sd, "Writer connection lost secure_delete = ON")
                                assertTrue(bt >= 0L, "Writer connection expected non-negative busy_timeout, got $bt")
                                assertEquals("wal", jm, "Expected WAL mode on Room-opened file DB")
                                assertEquals(1L, sync, "Writer connection expected synchronous = NORMAL (1)")
                                assertEquals(2L, tempStore, "Writer connection expected temp_store = MEMORY (2)")
                                assertEquals(-16384L, cacheSize, "Writer connection expected cache_size = -16384")
                            }
                        }
                    }
                }
                val readers = (0 until 6).map {
                    async(Dispatchers.IO) {
                        repeat(15) {
                            db.useReaderConnection { conn ->
                                val sd = conn.usePrepared("PRAGMA secure_delete") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val bt = conn.usePrepared("PRAGMA busy_timeout") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val jm = conn.usePrepared("PRAGMA journal_mode") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getText(0).lowercase()
                                }
                                val sync = conn.usePrepared("PRAGMA synchronous") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val tempStore = conn.usePrepared("PRAGMA temp_store") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                val cacheSize = conn.usePrepared("PRAGMA cache_size") { stmt ->
                                    assertTrue(stmt.step())
                                    stmt.getLong(0)
                                }
                                assertEquals(1L, sd, "Reader connection lost secure_delete = ON")
                                assertTrue(bt >= 0L, "Reader connection expected non-negative busy_timeout, got $bt")
                                assertEquals("wal", jm, "Expected WAL mode on pooled reader connection")
                                assertEquals(1L, sync, "Reader connection expected synchronous = NORMAL (1)")
                                assertEquals(2L, tempStore, "Reader connection expected temp_store = MEMORY (2)")
                                assertEquals(-16384L, cacheSize, "Reader connection expected cache_size = -16384")
                            }
                        }
                    }
                }
                (writers + readers).awaitAll()
            }

            // Also verify direct multi-connection open via SecureDeleteDriver under contention
            val rawDriver = SecureDeleteDriver(BundledSQLiteDriver())
            coroutineScope {
                (0 until 8).map { idx ->
                    async(Dispatchers.IO) {
                        rawDriver.open(dbFile.path).use { conn ->
                            assertEquals(1L, querySingleInt(conn, "PRAGMA secure_delete"))
                            assertEquals("wal", querySingleText(conn, "PRAGMA journal_mode").lowercase())
                            conn.execSQL("SELECT COUNT(*) FROM note")
                            if (idx % 2 == 0) {
                                conn.execSQL("PRAGMA wal_checkpoint(PASSIVE)")
                            }
                            assertEquals(1L, querySingleInt(conn, "PRAGMA secure_delete"))
                        }
                    }
                }.awaitAll()
            }
        } finally {
            db.close()
            tempDir.deleteRecursively()
        }
    }
}
