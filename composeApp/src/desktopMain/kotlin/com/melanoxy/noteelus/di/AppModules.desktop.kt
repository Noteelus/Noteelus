package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.ClipboardSharer
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.desktopNoteeKeyStore
import org.koin.dsl.module

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ClipboardSharer() }
    single<NoteeKeyStore> { desktopNoteeKeyStore() }
}