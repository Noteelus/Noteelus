package com.melanoxy.noteelus.testing.core

import androidx.room3.Room
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.buildNoteeDatabase

fun inMemoryNoteeDatabase(): NoteeDatabase {
    return Room.inMemoryDatabaseBuilder<NoteeDatabase>().buildNoteeDatabase()
}
