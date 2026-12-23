package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.IosBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.KeychainNoteeKeyStore
import com.melanoxy.noteelus.data.services.EmailComposer
import com.melanoxy.noteelus.data.services.IosEmailComposer
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.ShareSheetSharer
import com.melanoxy.noteelus.core.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.notee.NoteeApiFetcher
import io.ktor.client.engine.darwin.Darwin
import com.melanoxy.noteelus.data.services.noteeApiClient
import com.melanoxy.noteelus.data.services.AvSoundPlayer
import com.melanoxy.noteelus.data.services.BrowserOpener
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.IosBrowserOpener
import com.melanoxy.noteelus.data.services.IosPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.PdfDocumentRenderer
import com.melanoxy.noteelus.data.services.QuickLookFileOpener
import com.melanoxy.noteelus.data.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.IosMediaEditorEngine
import com.melanoxy.noteelus.data.services.OutsideVideoPlayer
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.data.drive.driveHttpClient
import org.koin.dsl.module
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.LOCK_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.IosDeviceSettings
import com.melanoxy.noteelus.data.lan.LAN_ROOM_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.lan.UnavailableLanTransport
import com.melanoxy.noteelus.data.services.CrashEventReporter
import com.melanoxy.noteelus.data.services.KtorCrashEventSender
import com.melanoxy.noteelus.data.services.crashEventHttpClient
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.IosAppUpdatePlatform
import com.melanoxy.noteelus.data.update.KtorUpdateManifestFetcher
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.updateHttpClient
import com.melanoxy.noteelus.ui.screens.settings.getAppVersion

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ShareSheetSharer() }
    single<EmailComposer> { IosEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Darwin)) }
    single<NoteeKeyStore> { KeychainNoteeKeyStore() }
    single<BackupFolder> { IosBackupFolder() }
    single<FileOpener> { QuickLookFileOpener() }
    single<BrowserOpener> { IosBrowserOpener() }
    single<SoundPlayer> { AvSoundPlayer() }
    single<VideoPlayer> { OutsideVideoPlayer }
    single<PdfDocumentRenderer> {
        val koinScope = this
        SealedPdfDocumentRenderer(IosPdfDocumentRenderer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<MediaEditorEngine> { IosMediaEditorEngine() }
    single<DeviceSettings> { IosDeviceSettings() }
    // Until the sign-in of this platform is built: Drive is not set up, and sync stays off
    single<DriveAuth> { UnavailableDriveAuth() }
    single { DriveClient(driveHttpClient(Darwin), get()) }
    single<com.melanoxy.noteelus.data.agenda.CalendarAuth> {
        com.melanoxy.noteelus.data.agenda.UnavailableCalendarAuth()
    }
    single<com.melanoxy.noteelus.data.agenda.CalendarApiClient> {
        com.melanoxy.noteelus.data.agenda.GoogleCalendarClient(driveHttpClient(Darwin), get())
    }
    single<com.melanoxy.noteelus.data.agenda.GoogleTasksApiClient> {
        com.melanoxy.noteelus.data.agenda.GoogleTasksClient(driveHttpClient(Darwin), get())
    }
    single<com.melanoxy.noteelus.data.agenda.AgendaReminderNotifier> {
        com.melanoxy.noteelus.data.agenda.IosAgendaReminderNotifier()
    }
    single { AppLock(KeychainNoteeKeyStore(service = LOCK_KEYCHAIN_SERVICE), get(), get()) }
    single { LanRoomKeyStore(KeychainNoteeKeyStore(service = LAN_ROOM_KEYCHAIN_SERVICE)) }
    single {
        AppUpdater(
            currentVersion = getAppVersion(),
            fetcher = KtorUpdateManifestFetcher(updateHttpClient(Darwin)),
            platform = IosAppUpdatePlatform,
            settings = get(),
            scope = get(),
        )
    }
    single {
        val versionFetcher = KtorUpdateManifestFetcher(updateHttpClient(Darwin))
        CrashEventReporter(
            sender = KtorCrashEventSender(crashEventHttpClient(Darwin)),
            settings = get(),
            latestVersionProvider = { (versionFetcher.fetch() as? UpdateFetchResult.Success)?.manifest?.version },
        )
    }
    single<LanTransport> { UnavailableLanTransport }
    single<com.melanoxy.noteelus.data.lan.LanDirectDiskWriter> { com.melanoxy.noteelus.data.lan.IosLanDirectDiskWriter() }
}
