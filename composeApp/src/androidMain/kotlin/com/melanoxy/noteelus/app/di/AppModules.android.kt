package com.melanoxy.noteelus.app.di

import com.melanoxy.noteelus.data.lan.LanWebShareServer
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.core.platform.AndroidRecoveryKeyPrinter
import com.melanoxy.noteelus.core.platform.RecoveryKeyPrinter
import com.melanoxy.noteelus.data.notes.services.AndroidBackupFolder
import com.melanoxy.noteelus.data.notes.services.BackupFolder
import com.melanoxy.noteelus.core.database.provideDatabaseBuilder
import com.melanoxy.noteelus.core.platform.AndroidNoteeKeyStore
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.AndroidEmailComposer
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.ShareSheetSharer
import com.melanoxy.noteelus.core.platform.KtorApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import io.ktor.client.engine.okhttp.OkHttp
import com.melanoxy.noteelus.core.platform.noteeApiClient
import org.koin.android.ext.koin.androidContext
import com.melanoxy.noteelus.core.platform.AndroidBrowserOpener
import com.melanoxy.noteelus.core.platform.BrowserOpener
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.data.notes.services.IntentFileOpener
import com.melanoxy.noteelus.core.platform.AndroidSystemClipboard
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFileOpener
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.data.notes.services.MediaSoundPlayer
import com.melanoxy.noteelus.core.platform.AndroidComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.AndroidPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.data.notes.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.AndroidMediaEditorEngine
import com.melanoxy.noteelus.core.platform.ImageTextReader
import com.melanoxy.noteelus.core.platform.AndroidImageTextReader
import com.melanoxy.noteelus.data.notes.services.MediaVideoPlayer
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveBackgroundSync
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.data.drive.AndroidDriveAuth
import com.melanoxy.noteelus.data.drive.AndroidDriveBackgroundSync
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.core.filekit.drop.AndroidClipboardAttachments
import com.melanoxy.noteelus.core.filekit.drop.ClipboardAttachments
import org.koin.dsl.module
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.AndroidSystemUnlock
import com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock
import com.melanoxy.noteelus.data.notes.lock.SystemUnlock
import com.melanoxy.noteelus.data.notes.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.AndroidDeviceSettings
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.data.lan.AndroidLanTransport
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.core.platform.CrashEventReporter
import com.melanoxy.noteelus.core.platform.KtorCrashEventSender
import com.melanoxy.noteelus.core.platform.crashEventHttpClient
import com.melanoxy.noteelus.data.update.AndroidAppUpdatePlatform
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.KtorUpdateManifestFetcher
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.updateDownloadHttpClient
import com.melanoxy.noteelus.data.update.updateHttpClient
import com.melanoxy.noteelus.core.common.getAppVersion

actual fun platformModule(
) = module {
    single { provideDatabaseBuilder(androidContext()) }
    single<FileStorageManager> { FileStorageManagerImpl(androidContext()) }
    single<NoteSharer> { ShareSheetSharer() }
    single<EmailComposer> { AndroidEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(OkHttp)) }
    single<NoteeKeyStore> { AndroidNoteeKeyStore(androidContext()) }
    single<BackupFolder> { AndroidBackupFolder(androidContext()) }
    single<ComicExternalFolderAccess> { AndroidComicExternalFolderAccess(androidContext()) }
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
    single<ImageTextReader> { AndroidImageTextReader() }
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
        ComicHiddenLock(
            store = AndroidNoteeKeyStore(
                androidContext(),
                preferencesName = "noteelus_comic_hidden_lock",
                alias = "noteelus-comic-hidden-lock",
            ),
            scope = get(),
            appLock = getOrNull(),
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
    single<LanWebShare> { LanWebShareServer() }
    single<com.melanoxy.noteelus.data.lan.ComicLanHost> { com.melanoxy.noteelus.data.lan.ComicLanServer() }
    single<com.melanoxy.noteelus.data.lan.ComicLanClient> { com.melanoxy.noteelus.data.lan.ComicLanHttpClient() }
    single<com.melanoxy.noteelus.data.lan.ComicLanDiscovery> { com.melanoxy.noteelus.data.lan.ComicLanUdpDiscovery() }
    single<LanTransport> {
        AndroidLanTransport(context = androidContext(), settings = get(), scope = get())
    }
    single<com.melanoxy.noteelus.data.lan.LanDirectDiskWriter> {
        com.melanoxy.noteelus.data.lan.AndroidLanDirectDiskWriter(context = androidContext())
    }
}
