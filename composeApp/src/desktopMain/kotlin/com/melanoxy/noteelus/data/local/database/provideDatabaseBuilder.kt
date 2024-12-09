package com.melanoxy.noteelus.data.local.database

import androidx.room.Room
import androidx.room.RoomDatabase
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
import java.io.File

fun provideDatabaseBuilder(): RoomDatabase.Builder<NoteeDatabase> {
    val dbFile = File(System.getProperty("java.io.tmpdir"), NOTEE_DATABASE_NAME)
    return Room.databaseBuilder<NoteeDatabase>(
        name = dbFile.absolutePath,
    )
}