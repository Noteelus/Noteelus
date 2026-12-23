package com.melanoxy.noteelus

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

// The database lives in Application Support, which the Files app never shows: Documents holds the
// auto backups, and Files shows it to the user
fun provideDatabaseBuilder(): RoomDatabase.Builder<NoteeDatabase> {
    val directory = directoryOf(NSApplicationSupportDirectory)
    moveFromDocuments(to = directory)
    return Room.databaseBuilder<NoteeDatabase>(
        name = "$directory/$NOTEE_DATABASE_NAME",
    )
}

// Until now the database was in Documents. It moves once, with its journal files, and only when
// Application Support has none yet: nothing is ever overwritten
@OptIn(ExperimentalForeignApi::class)
private fun moveFromDocuments(to: String) {
    val manager = NSFileManager.defaultManager
    val documents = directoryOf(NSDocumentDirectory)
    val old = "$documents/$NOTEE_DATABASE_NAME"
    val new = "$to/$NOTEE_DATABASE_NAME"
    if (!manager.fileExistsAtPath(old) || manager.fileExistsAtPath(new)) return
    // The journal files first, the database last: its arrival marks the move done, so a move cut
    // short is finished at the next launch and the database never opens without its journal
    listOf("-wal", "-shm").forEach { suffix ->
        if (manager.fileExistsAtPath(old + suffix) && !manager.fileExistsAtPath(new + suffix)) {
            manager.moveItemAtPath(old + suffix, toPath = new + suffix, error = null)
        }
    }
    manager.moveItemAtPath(old, toPath = new, error = null)
}

@OptIn(ExperimentalForeignApi::class)
private fun directoryOf(kind: ULong): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = kind,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(url?.path)
}
