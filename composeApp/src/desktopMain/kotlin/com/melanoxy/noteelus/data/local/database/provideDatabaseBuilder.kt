package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import java.io.File

// In its own subfolder, apart from the attachments, which are saved at the root of the app data
// folder under a random name (see storageFileName)
fun databaseFile(): File {
    return File(appDataDirectory(), "database/$NOTEE_DATABASE_NAME").apply {
        parentFile.mkdirs()
    }
}

fun provideDatabaseBuilder(): RoomDatabase.Builder<NoteeDatabase> {
    return Room.databaseBuilder<NoteeDatabase>(
        name = databaseFile().absolutePath,
    )
}
