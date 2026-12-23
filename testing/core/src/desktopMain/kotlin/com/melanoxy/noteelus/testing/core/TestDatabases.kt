package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.di.buildNoteeDatabase

fun inMemoryNoteeDatabase(): NoteeDatabase {
    return Room.inMemoryDatabaseBuilder<NoteeDatabase>().buildNoteeDatabase()
}
