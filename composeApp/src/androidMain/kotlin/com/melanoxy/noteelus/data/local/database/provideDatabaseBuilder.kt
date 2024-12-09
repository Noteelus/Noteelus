package com.melanoxy.noteelus.data.local.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME

fun provideDatabaseBuilder(context: Context): RoomDatabase.Builder<NoteeDatabase> {
    val appContext = context.applicationContext
    val dbFile = appContext.getDatabasePath(NOTEE_DATABASE_NAME)
    return Room.databaseBuilder<NoteeDatabase>(
        context = appContext,
        name = dbFile.absolutePath
    )
}