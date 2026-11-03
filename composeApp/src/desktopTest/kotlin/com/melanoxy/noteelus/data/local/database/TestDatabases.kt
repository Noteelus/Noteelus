package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.di.databaseModule
import org.koin.dsl.koinApplication
import org.koin.dsl.module

// Goes through the real databaseModule so the tests open the database exactly like the app does
fun noteeDatabaseFrom(builder: RoomDatabase.Builder<NoteeDatabase>): NoteeDatabase {
    return koinApplication {
        modules(databaseModule, module { single { builder } })
    }.koin.get()
}

fun inMemoryNoteeDatabase(): NoteeDatabase {
    return noteeDatabaseFrom(Room.inMemoryDatabaseBuilder<NoteeDatabase>())
}
