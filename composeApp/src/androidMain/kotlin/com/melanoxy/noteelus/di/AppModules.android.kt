package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.AndroidBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.AndroidNoteeKeyStore
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.ShareSheetSharer
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.notee.NoteeApiFetcher
import io.ktor.client.engine.okhttp.OkHttp
import com.melanoxy.noteelus.data.services.noteeApiClient
import org.koin.android.ext.koin.androidContext
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.IntentFileOpener
import com.melanoxy.noteelus.data.services.MediaSoundPlayer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.OutsideVideoPlayer
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.AndroidDriveAuth
import com.melanoxy.noteelus.data.drive.driveHttpClient
import org.koin.dsl.module

actual fun platformModule(
) = module {
    single { provideDatabaseBuilder(androidContext()) }
    single<FileStorageManager> { FileStorageManagerImpl(androidContext()) }
    single<NoteSharer> { ShareSheetSharer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(OkHttp)) }
    single<NoteeKeyStore> { AndroidNoteeKeyStore(androidContext()) }
    single<BackupFolder> { AndroidBackupFolder(androidContext()) }
    single<FileOpener> { IntentFileOpener() }
    single<SoundPlayer> { MediaSoundPlayer() }
    single<VideoPlayer> { OutsideVideoPlayer }
    single<DriveAuth> { AndroidDriveAuth(androidContext(), driveHttpClient(OkHttp)) }
    single { DriveClient(driveHttpClient(OkHttp), get()) }
}
