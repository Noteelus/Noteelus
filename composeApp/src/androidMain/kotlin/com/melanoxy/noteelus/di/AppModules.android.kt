package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.AndroidRecoveryKeyPrinter
import com.melanoxy.noteelus.ui.components.items.vault.RecoveryKeyPrinter
import com.melanoxy.noteelus.data.services.AndroidBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.AndroidNoteeKeyStore
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.AndroidEmailComposer
import com.melanoxy.noteelus.data.services.EmailComposer
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.ShareSheetSharer
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.notee.NoteeApiFetcher
import io.ktor.client.engine.okhttp.OkHttp
import com.melanoxy.noteelus.data.services.noteeApiClient
import org.koin.android.ext.koin.androidContext
import com.melanoxy.noteelus.data.services.AndroidBrowserOpener
import com.melanoxy.noteelus.data.services.BrowserOpener
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.IntentFileOpener
import com.melanoxy.noteelus.data.services.AndroidSystemClipboard
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFileOpener
import com.melanoxy.noteelus.data.vault.SystemClipboard
import com.melanoxy.noteelus.data.services.MediaSoundPlayer
import com.melanoxy.noteelus.data.services.AndroidPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.PdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.AndroidMediaEditorEngine
import com.melanoxy.noteelus.data.services.MediaVideoPlayer
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveBackgroundSync
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.AndroidDriveAuth
import com.melanoxy.noteelus.data.drive.AndroidDriveBackgroundSync
import com.melanoxy.noteelus.data.drive.driveHttpClient
import com.melanoxy.noteelus.ui.components.fileDrop.AndroidClipboardAttachments
import com.melanoxy.noteelus.ui.components.fileDrop.ClipboardAttachments
import org.koin.dsl.module
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.AndroidSystemUnlock
import com.melanoxy.noteelus.data.lock.SystemUnlock
import com.melanoxy.noteelus.data.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.AndroidDeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.lan.AndroidLanTransport
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.services.CrashEventReporter
import com.melanoxy.noteelus.data.services.KtorCrashEventSender
import com.melanoxy.noteelus.data.services.crashEventHttpClient
import com.melanoxy.noteelus.data.update.AndroidAppUpdatePlatform
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.KtorUpdateManifestFetcher
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.updateDownloadHttpClient
import com.melanoxy.noteelus.data.update.updateHttpClient
import com.melanoxy.noteelus.ui.screens.settings.getAppVersion

actual fun platformModule(
) = module {
    single { provideDatabaseBuilder(androidContext()) }
    single<FileStorageManager> { FileStorageManagerImpl(androidContext()) }
    single<NoteSharer> { ShareSheetSharer() }
    single<EmailComposer> { AndroidEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(OkHttp)) }
    single<NoteeKeyStore> { AndroidNoteeKeyStore(androidContext()) }
    single<BackupFolder> { AndroidBackupFolder(androidContext()) }
    // A sealed file is opened into the open/ folder first, for the app that opens it
    single<FileOpener> {
        val koinScope = this
        SealedFileOpener(IntentFileOpener()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<BrowserOpener> { AndroidBrowserOpener(androidContext()) }
    single<SystemClipboard> { AndroidSystemClipboard(androidContext()) }
    // The recovery key printed through Android's print screen
    single<RecoveryKeyPrinter> { AndroidRecoveryKeyPrinter(androidContext()) }
    // Ctrl+V of a hardware keyboard pastes a picture the clipboard holds, as on the desktop
    single<ClipboardAttachments> { AndroidClipboardAttachments(androidContext()) }
    single<SoundPlayer> {
        val koinScope = this
        MediaSoundPlayer { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<VideoPlayer> {
        val koinScope = this
        MediaVideoPlayer(androidContext()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<PdfDocumentRenderer> {
        val koinScope = this
        SealedPdfDocumentRenderer(AndroidPdfDocumentRenderer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<MediaEditorEngine> { AndroidMediaEditorEngine() }
    single<DeviceSettings> { AndroidDeviceSettings(androidContext()) }
    single<DriveAuth> {
        val calendarAuth = get<com.melanoxy.noteelus.data.agenda.CalendarAuth>() as? com.melanoxy.noteelus.data.agenda.AndroidCalendarAuth
        AndroidDriveAuth(
            context = androidContext(),
            http = driveHttpClient(OkHttp),
            onCalendarGrant = calendarAuth?.let { cal ->
                { email, accessToken -> cal.adoptGrant(email, accessToken) }
            },
        )
    }
    single<DriveBackgroundSync> { AndroidDriveBackgroundSync(androidContext()) }
    single { DriveClient(driveHttpClient(OkHttp), get()) }
    single<com.melanoxy.noteelus.data.agenda.CalendarAuth> {
        com.melanoxy.noteelus.data.agenda.AndroidCalendarAuth(androidContext(), driveHttpClient(OkHttp))
    }
    single<com.melanoxy.noteelus.data.agenda.CalendarApiClient> {
        com.melanoxy.noteelus.data.agenda.GoogleCalendarClient(driveHttpClient(OkHttp), get())
    }
    single<com.melanoxy.noteelus.data.agenda.GoogleTasksApiClient> {
        com.melanoxy.noteelus.data.agenda.GoogleTasksClient(driveHttpClient(OkHttp), get())
    }
    single<com.melanoxy.noteelus.data.agenda.AgendaReminderNotifier> {
        com.melanoxy.noteelus.data.agenda.AndroidAgendaReminderNotifier(androidContext())
    }
    single<SystemUnlock> { AndroidSystemUnlock(androidContext()) }
    single { VaultBiometricKeyStore(AndroidNoteeKeyStore(androidContext(), preferencesName = "noteelus_vault_bio", alias = "noteelus-vault-bio")) }
    // The lock's item in preferences and under an AndroidKeyStore key of its own, apart from the api keys
    single {
        AppLock(
            AndroidNoteeKeyStore(androidContext(), preferencesName = "noteelus_lock", alias = "noteelus-lock"), get(), get(),
            system = get(),
        )
    }
    single {
        LanRoomKeyStore(
            AndroidNoteeKeyStore(androidContext(), preferencesName = "noteelus_lan_rooms", alias = "noteelus-lan-rooms")
        )
    }
    single {
        AppUpdater(
            currentVersion = getAppVersion(),
            fetcher = KtorUpdateManifestFetcher(updateHttpClient(OkHttp)),
            platform = AndroidAppUpdatePlatform(androidContext(), updateDownloadHttpClient(OkHttp)),
            settings = get(),
            scope = get(),
        )
    }
    single {
        val versionFetcher = KtorUpdateManifestFetcher(updateHttpClient(OkHttp))
        CrashEventReporter(
            sender = KtorCrashEventSender(crashEventHttpClient(OkHttp)),
            settings = get(),
            latestVersionProvider = { (versionFetcher.fetch() as? UpdateFetchResult.Success)?.manifest?.version },
        )
    }
    single<LanTransport> {
        AndroidLanTransport(context = androidContext(), settings = get(), scope = get())
    }
    single<com.melanoxy.noteelus.data.lan.LanDirectDiskWriter> {
        com.melanoxy.noteelus.data.lan.AndroidLanDirectDiskWriter(context = androidContext())
    }
}
