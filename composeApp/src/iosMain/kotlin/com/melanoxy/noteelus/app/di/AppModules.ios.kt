package com.melanoxy.noteelus.app.di

import com.melanoxy.noteelus.data.lan.LanWebShareServer
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.data.notes.services.IosBackupFolder
import com.melanoxy.noteelus.data.notes.services.BackupFolder
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.KeychainNoteeKeyStore
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.IosEmailComposer
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.ShareSheetSharer
import com.melanoxy.noteelus.core.database.provideDatabaseBuilder
import com.melanoxy.noteelus.core.platform.KtorApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import io.ktor.client.engine.darwin.Darwin
import com.melanoxy.noteelus.core.platform.noteeApiClient
import com.melanoxy.noteelus.core.platform.AvSoundPlayer
import com.melanoxy.noteelus.core.platform.BrowserOpener
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.IosBrowserOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.IosComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.IosPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.QuickLookFileOpener
import com.melanoxy.noteelus.core.platform.IosSystemClipboard
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.data.notes.lock.IosSystemUnlock
import com.melanoxy.noteelus.data.notes.lock.SystemUnlock
import com.melanoxy.noteelus.data.notes.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.data.notes.vault.SealedFileOpener
import com.melanoxy.noteelus.data.notes.vault.SealedSoundPlayer
import com.melanoxy.noteelus.data.notes.vault.SealedVideoPlayer
import com.melanoxy.noteelus.data.notes.vault.VAULT_BIOMETRIC_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.notes.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.IosMediaEditorEngine
import com.melanoxy.noteelus.core.platform.ImageTextReader
import com.melanoxy.noteelus.core.platform.IosImageTextReader
import com.melanoxy.noteelus.core.platform.OutsideVideoPlayer
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.drive.IosDriveAuth
import org.koin.dsl.module
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.COMIC_HIDDEN_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock
import com.melanoxy.noteelus.data.notes.lock.LOCK_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.IosDeviceSettings
import com.melanoxy.noteelus.data.lan.LAN_ROOM_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.lan.UnavailableLanTransport
import com.melanoxy.noteelus.core.platform.CrashEventReporter
import com.melanoxy.noteelus.core.platform.KtorCrashEventSender
import com.melanoxy.noteelus.core.platform.crashEventHttpClient
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.IosAppUpdatePlatform
import com.melanoxy.noteelus.data.update.KtorUpdateManifestFetcher
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.updateHttpClient
import com.melanoxy.noteelus.core.common.getAppVersion

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ShareSheetSharer() }
    single<EmailComposer> { IosEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Darwin)) }
    single<NoteeKeyStore> { KeychainNoteeKeyStore() }
    single<BackupFolder> { IosBackupFolder() }
    single<ComicExternalFolderAccess> { IosComicExternalFolderAccess() }
    single<FileOpener> {
        val koinScope = this
        SealedFileOpener(QuickLookFileOpener()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<BrowserOpener> { IosBrowserOpener() }
    single<SystemClipboard> { IosSystemClipboard() }
    single<SoundPlayer> {
        val koinScope = this
        SealedSoundPlayer(AvSoundPlayer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<VideoPlayer> {
        val koinScope = this
        SealedVideoPlayer(OutsideVideoPlayer) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<PdfDocumentRenderer> {
        val koinScope = this
        SealedPdfDocumentRenderer(IosPdfDocumentRenderer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<MediaEditorEngine> { IosMediaEditorEngine() }
    single<ImageTextReader> { IosImageTextReader() }
    single<DeviceSettings> { IosDeviceSettings() }
    single<DriveAuth> { IosDriveAuth(driveHttpClient(Darwin)) }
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
    single<SystemUnlock> { IosSystemUnlock() }
    single { VaultBiometricKeyStore(KeychainNoteeKeyStore(service = VAULT_BIOMETRIC_KEYCHAIN_SERVICE)) }
    single { AppLock(KeychainNoteeKeyStore(service = LOCK_KEYCHAIN_SERVICE), get(), get(), system = get()) }
    single {
        ComicHiddenLock(
            store = KeychainNoteeKeyStore(service = COMIC_HIDDEN_KEYCHAIN_SERVICE),
            scope = get(),
            appLock = getOrNull(),
            system = get(),
        )
    }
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
    single<LanWebShare> { LanWebShareServer() }
    single<com.melanoxy.noteelus.data.lan.ComicLanHost> { com.melanoxy.noteelus.data.lan.ComicLanServer() }
    single<com.melanoxy.noteelus.data.lan.ComicLanClient> { com.melanoxy.noteelus.data.lan.ComicLanHttpClient() }
    single<com.melanoxy.noteelus.data.lan.ComicLanDiscovery> { com.melanoxy.noteelus.data.lan.ComicLanUdpDiscovery() }
    single<com.melanoxy.noteelus.data.lan.LanDirectDiskWriter> { com.melanoxy.noteelus.data.lan.IosLanDirectDiskWriter() }
}
