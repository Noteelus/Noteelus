package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.IosBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.ShareSheetSharer
import com.melanoxy.noteelus.provideDatabaseBuilder
import org.koin.dsl.module

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ShareSheetSharer() }
    single<BackupFolder> { IosBackupFolder() }
}