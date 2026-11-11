package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.DesktopBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.ClipboardSharer
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.notee.NoteeApiFetcher
import io.ktor.client.engine.java.Java
import com.melanoxy.noteelus.data.services.noteeApiClient
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.desktopNoteeKeyStore
import com.melanoxy.noteelus.data.services.DesktopFileOpener
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.JavaSoundPlayer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.data.drive.driveHttpClient
import org.koin.dsl.module

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ClipboardSharer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Java)) }
    single<NoteeKeyStore> { desktopNoteeKeyStore() }
    single<BackupFolder> { DesktopBackupFolder() }
    single<FileOpener> { DesktopFileOpener() }
    single<SoundPlayer> { JavaSoundPlayer() }
    // Until the sign-in of this platform is built: Drive is not set up, and sync stays off
    single<DriveAuth> { UnavailableDriveAuth() }
    single { DriveClient(driveHttpClient(Java), get()) }
}
