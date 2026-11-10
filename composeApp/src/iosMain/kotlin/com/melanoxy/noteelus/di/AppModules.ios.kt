package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.IosBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.KeychainNoteeKeyStore
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.ShareSheetSharer
import com.melanoxy.noteelus.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.notee.NoteeApiFetcher
import io.ktor.client.engine.darwin.Darwin
import com.melanoxy.noteelus.data.services.noteeApiClient
import com.melanoxy.noteelus.data.services.AvSoundPlayer
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.QuickLookFileOpener
import com.melanoxy.noteelus.data.services.SoundPlayer
import org.koin.dsl.module

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ShareSheetSharer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Darwin)) }
    single<NoteeKeyStore> { KeychainNoteeKeyStore() }
    single<BackupFolder> { IosBackupFolder() }
    single<FileOpener> { QuickLookFileOpener() }
    single<SoundPlayer> { AvSoundPlayer() }
}
