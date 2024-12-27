package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual fun platformModule(
) = module {
    single { provideDatabaseBuilder(androidContext()) }
    single<FileStorageManager> { FileStorageManagerImpl(androidContext()) }
}