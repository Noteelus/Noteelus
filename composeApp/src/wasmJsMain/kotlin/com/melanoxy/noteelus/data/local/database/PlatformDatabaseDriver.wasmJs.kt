package com.melanoxy.noteelus.data.local.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import org.w3c.dom.Worker
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun createSqliteModuleWorker(): Worker =
    js("new Worker('./sqlite-worker.js', { type: 'module' })")

internal fun provideDatabaseBuilder(): RoomDatabase.Builder<NoteeDatabase> =
    Room.inMemoryDatabaseBuilder<NoteeDatabase>()

internal actual fun RoomDatabase.Builder<NoteeDatabase>.configurePlatformDriver(): RoomDatabase.Builder<NoteeDatabase> =
    setDriver(WebWorkerSQLiteDriver(createSqliteModuleWorker()))
