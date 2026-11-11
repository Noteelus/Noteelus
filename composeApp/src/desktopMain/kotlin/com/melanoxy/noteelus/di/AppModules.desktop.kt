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
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.OutsideVideoPlayer
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.DesktopDriveAuth
import com.melanoxy.noteelus.data.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_ID
import com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_SECRET
import com.melanoxy.noteelus.data.drive.driveHttpClient
import com.melanoxy.noteelus.data.drive.driveKeyStore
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
    single<VideoPlayer> { OutsideVideoPlayer }
    // The secret is the build's (composeApp/build.gradle.kts): empty, Drive is not set up.
    // The self-test and the tests build this same graph on notes of their own: with the owner's
    // sign-in from the keychain they would send those notes to his Drive. They say noteelus.drive=off
    // before the graph is built, and Drive then does not exist for them
    single<DriveAuth> {
        if (System.getProperty(DRIVE_SWITCH) == "off") UnavailableDriveAuth()
        else DesktopDriveAuth(
            clientId = GOOGLE_DESKTOP_CLIENT_ID,
            clientSecret = GOOGLE_DESKTOP_CLIENT_SECRET,
            http = driveHttpClient(Java),
            store = driveKeyStore(),
        )
    }
    single { DriveClient(driveHttpClient(Java), get()) }
}

// The system property that takes Drive out of this process: "off" for the self-test and the tests
const val DRIVE_SWITCH = "noteelus.drive"
