package com.melanoxy.noteelus

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

fun provideDatabaseBuilder(): RoomDatabase.Builder<NoteeDatabase> {
    val dbFilePath = documentDirectory() + "/$NOTEE_DATABASE_NAME"
    return Room.databaseBuilder<NoteeDatabase>(
        name = dbFilePath,
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun documentDirectory(): String {
    val documentDirectory = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = false,
        error = null,
    )
    return requireNotNull(documentDirectory?.path)
}