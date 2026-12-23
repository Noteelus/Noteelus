package com.melanoxy.noteelus.data.local.database

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

// Every connection zeroes the pages it frees (PRAGMA secure_delete), so that a text sealed over or
// deleted leaves no copy in the file's free pages. Per connection: SQLite forgets it with each one
internal class SecureDeleteDriver(private val driver: SQLiteDriver) : SQLiteDriver {
    override val hasConnectionPool: Boolean get() = driver.hasConnectionPool

    override fun open(fileName: String): SQLiteConnection =
        driver.open(fileName).also {
            it.execSQL("PRAGMA secure_delete = ON")
            it.execSQL("PRAGMA synchronous = NORMAL")
            it.execSQL("PRAGMA temp_store = MEMORY")
            it.execSQL("PRAGMA cache_size = -16384")
        }
}

internal actual fun RoomDatabase.Builder<NoteeDatabase>.configurePlatformDriver(): RoomDatabase.Builder<NoteeDatabase> =
    setDriver(SecureDeleteDriver(BundledSQLiteDriver()))
        .setQueryCoroutineContext(Dispatchers.IO)
