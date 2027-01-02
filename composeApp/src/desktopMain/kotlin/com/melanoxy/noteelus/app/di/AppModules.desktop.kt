package com.melanoxy.noteelus.app.di

import com.melanoxy.noteelus.data.lan.LanWebShareServer
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.core.common.CRASH_REPORT_SWITCH
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.common.LAN_SWITCH
import com.melanoxy.noteelus.core.common.NOTIFICATIONS_SWITCH
import com.melanoxy.noteelus.core.common.UPDATE_SWITCH
import com.melanoxy.noteelus.core.platform.AwtRecoveryKeyPrinter
import com.melanoxy.noteelus.core.platform.RecoveryKeyPrinter
import com.melanoxy.noteelus.data.update.install.DesktopPhoneInstaller
import com.melanoxy.noteelus.data.update.install.PhoneInstaller
import com.melanoxy.noteelus.data.notes.services.DesktopBackupFolder
import com.melanoxy.noteelus.data.notes.services.BackupFolder
import com.melanoxy.noteelus.core.database.provideDatabaseBuilder
import com.melanoxy.noteelus.core.platform.ClipboardSharer
import com.melanoxy.noteelus.core.platform.DesktopEmailComposer
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.KtorApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import io.ktor.client.engine.java.Java
import com.melanoxy.noteelus.core.platform.noteeApiClient
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.desktopNoteeKeyStore
import com.melanoxy.noteelus.core.platform.BrowserOpener
import com.melanoxy.noteelus.core.platform.DesktopBrowserOpener
import com.melanoxy.noteelus.core.platform.DesktopFileOpener
import com.melanoxy.noteelus.app.services.AwtSystemClipboard
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFileOpener
import com.melanoxy.noteelus.data.notes.vault.SealedSoundPlayer
import com.melanoxy.noteelus.data.notes.vault.SealedVideoPlayer
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.DesktopComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.DesktopPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.JavaFxSoundPlayer
import com.melanoxy.noteelus.core.platform.MacAvSoundPlayer
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.data.notes.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine
import com.melanoxy.noteelus.core.platform.ImageTextReader
import com.melanoxy.noteelus.core.platform.DesktopImageTextReader
import com.melanoxy.noteelus.core.platform.JavaFxVideoPlayer
import com.melanoxy.noteelus.core.platform.MacAvVideoPlayer
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.data.drive.DesktopDriveAuth
import com.melanoxy.noteelus.core.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_ID
import com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_SECRET
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.drive.DRIVE_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.core.platform.MemoryNoteeKeyStore
import com.melanoxy.noteelus.core.platform.NOTEE_KEYS_SERVICE
import org.koin.dsl.module
import com.melanoxy.noteelus.core.filekit.drop.AwtClipboardAttachments
import com.melanoxy.noteelus.core.filekit.drop.ClipboardAttachments
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.COMIC_HIDDEN_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.lock.LOCK_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.data.notes.lock.MacSystemUnlock
import com.melanoxy.noteelus.data.notes.lock.SystemUnlock
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.data.notes.lock.UnavailableSystemUnlock
import com.melanoxy.noteelus.data.notes.lock.WindowsSystemUnlock
import com.melanoxy.noteelus.data.notes.vault.VAULT_BIOMETRIC_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.notes.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.FileDeviceSettings
import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.data.lan.DesktopLanTransport
import com.melanoxy.noteelus.data.lan.LAN_ROOM_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.lan.UnavailableLanTransport
import com.melanoxy.noteelus.core.platform.CrashEventReporter
import com.melanoxy.noteelus.core.platform.KtorCrashEventSender
import com.melanoxy.noteelus.core.platform.NoOpCrashEventSender
import com.melanoxy.noteelus.core.platform.crashEventHttpClient
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.DesktopAppUpdatePlatform
import com.melanoxy.noteelus.data.update.DisabledAppUpdatePlatform
import com.melanoxy.noteelus.data.update.KtorUpdateManifestFetcher
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.isRunningInSnap
import com.melanoxy.noteelus.data.update.updateDownloadHttpClient
import com.melanoxy.noteelus.data.update.updateHttpClient
import com.melanoxy.noteelus.core.common.getAppVersion
import java.io.File

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ClipboardSharer() }
    single<EmailComposer> { DesktopEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Java)) }
    single<NoteeKeyStore> { appKeyStore() }
    single<BackupFolder> { DesktopBackupFolder() }
    single<ComicExternalFolderAccess> { DesktopComicExternalFolderAccess() }
    // A sealed file is opened into the open/ folder first, for its app or its player
    single<FileOpener> {
        val koinScope = this
        SealedFileOpener(DesktopFileOpener()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<BrowserOpener> { DesktopBrowserOpener() }
    single<SystemClipboard> { AwtSystemClipboard() }
    // The recovery key printed through the system's print dialog
    single<RecoveryKeyPrinter> { AwtRecoveryKeyPrinter() }
    single<PhoneInstaller> { DesktopPhoneInstaller() }
    single<SoundPlayer> {
        val koinScope = this
        val inner: SoundPlayer = if (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) {
            MacAvSoundPlayer()
        } else {
            JavaFxSoundPlayer()
        }
        SealedSoundPlayer(inner) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<VideoPlayer> {
        val koinScope = this
        val inner: VideoPlayer = if (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) {
            MacAvVideoPlayer()
        } else {
            JavaFxVideoPlayer()
        }
        SealedVideoPlayer(inner) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<PdfDocumentRenderer> {
        val koinScope = this
        SealedPdfDocumentRenderer(DesktopPdfDocumentRenderer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<MediaEditorEngine> { DesktopMediaEditorEngine() }
    single<ImageTextReader> { DesktopImageTextReader() }
    single<ClipboardAttachments> { AwtClipboardAttachments() }
    // In the database's folder, out of the attachments' one, which the self-test and a test that
    // moves the data folder move too
    single<DeviceSettings> { FileDeviceSettings(File(appDataDirectory(), "database/settings.properties")) }
    // The secret is the build's (composeApp/build.gradle.kts): empty, Drive is not set up.
    // The self-test and the tests build this same graph on notes of their own: with the owner's
    // sign-in from the keychain they would send those notes to his Drive. They say noteelus.drive=off
    // before the graph is built, and Drive then does not exist for them
    single<DriveAuth> {
        if (System.getProperty(DRIVE_SWITCH) == "off") UnavailableDriveAuth()
        else {
            val calendarAuth = get<com.melanoxy.noteelus.data.agenda.CalendarAuth>() as? com.melanoxy.noteelus.data.agenda.DesktopCalendarAuth
            DesktopDriveAuth(
                clientId = GOOGLE_DESKTOP_CLIENT_ID,
                clientSecret = GOOGLE_DESKTOP_CLIENT_SECRET,
                http = driveHttpClient(Java),
                store = appKeyStore(DRIVE_KEYCHAIN_SERVICE),
                onCalendarGrant = calendarAuth?.let { cal ->
                    { email, refresh, access, expires ->
                        cal.adoptGrant(email, refresh, access, expires)
                    }
                },
            )
        }
    }
    single { DriveClient(driveHttpClient(Java), get()) }
    single<com.melanoxy.noteelus.data.agenda.CalendarAuth> {
        if (System.getProperty(DRIVE_SWITCH) == "off") com.melanoxy.noteelus.data.agenda.UnavailableCalendarAuth()
        else com.melanoxy.noteelus.data.agenda.DesktopCalendarAuth(
            clientId = GOOGLE_DESKTOP_CLIENT_ID,
            clientSecret = GOOGLE_DESKTOP_CLIENT_SECRET,
            http = driveHttpClient(Java),
            store = appKeyStore(com.melanoxy.noteelus.data.agenda.CALENDAR_KEYCHAIN_SERVICE),
        )
    }
    single<com.melanoxy.noteelus.data.agenda.CalendarApiClient> {
        com.melanoxy.noteelus.data.agenda.GoogleCalendarClient(driveHttpClient(Java), get())
    }
    single<com.melanoxy.noteelus.data.agenda.GoogleTasksApiClient> {
        com.melanoxy.noteelus.data.agenda.GoogleTasksClient(driveHttpClient(Java), get())
    }
    single<com.melanoxy.noteelus.data.agenda.AgendaReminderNotifier> {
        if (System.getProperty(NOTIFICATIONS_SWITCH) == "off" || System.getProperty(UPDATE_SWITCH) == "off") {
            com.melanoxy.noteelus.data.agenda.NoOpAgendaReminderNotifier
        } else {
            com.melanoxy.noteelus.data.agenda.DesktopAgendaReminderNotifier()
        }
    }
    // The lock's own keychain service. The self-test and the tests say noteelus.lock=memory: a lock
    // the owner set on this machine never meets them, and theirs never reaches his keychain
    single<SystemUnlock> {
        val inMemory = System.getProperty(LOCK_STORE_SWITCH) == "memory" || keysStayInMemory()
        when {
            inMemory -> UnavailableSystemUnlock
            PlatformUtil.current == Platform.MacOS -> MacSystemUnlock()
            PlatformUtil.current == Platform.Windows -> WindowsSystemUnlock()
            else -> UnavailableSystemUnlock
        }
    }
    single {
        val inMemory = System.getProperty(LOCK_STORE_SWITCH) == "memory" || keysStayInMemory()
        val store = if (inMemory) InMemoryLockStore() else desktopNoteeKeyStore(service = VAULT_BIOMETRIC_KEYCHAIN_SERVICE)
        VaultBiometricKeyStore(store)
    }
    single {
        val inMemory = System.getProperty(LOCK_STORE_SWITCH) == "memory" || keysStayInMemory()
        val store = if (inMemory) InMemoryLockStore() else desktopNoteeKeyStore(service = LOCK_KEYCHAIN_SERVICE)
        AppLock(store, get(), get(), system = get())
    }
    single {
        val inMemory = System.getProperty(LOCK_STORE_SWITCH) == "memory" || keysStayInMemory()
        val store = if (inMemory) InMemoryLockStore() else desktopNoteeKeyStore(service = COMIC_HIDDEN_KEYCHAIN_SERVICE)
        ComicHiddenLock(store = store, scope = get(), appLock = getOrNull(), system = get())
    }
    single {
        val inMemory = System.getProperty(LOCK_STORE_SWITCH) == "memory" || keysStayInMemory()
        val store = if (inMemory) InMemoryLockStore() else desktopNoteeKeyStore(service = LAN_ROOM_KEYCHAIN_SERVICE)
        LanRoomKeyStore(store)
    }
    if (!isRunningInSnap()) {
        single {
            val updatesEnabled = System.getProperty(UPDATE_SWITCH) != "off"
            AppUpdater(
                currentVersion = getAppVersion(),
                fetcher = KtorUpdateManifestFetcher(updateHttpClient(Java)),
                platform = if (updatesEnabled) DesktopAppUpdatePlatform(updateDownloadHttpClient(Java)) else DisabledAppUpdatePlatform,
                settings = get(),
                scope = get(),
                enabled = updatesEnabled,
            )
        }
    }
    single {
        val crashReportingEnabled = System.getProperty(CRASH_REPORT_SWITCH) != "off" &&
            System.getProperty(UPDATE_SWITCH) != "off" &&
            !keysStayInMemory()
        val versionFetcher = if (crashReportingEnabled) KtorUpdateManifestFetcher(updateHttpClient(Java)) else null
        CrashEventReporter(
            sender = if (crashReportingEnabled) KtorCrashEventSender(crashEventHttpClient(Java)) else NoOpCrashEventSender,
            settings = get(),
            isAvailable = true,
            sendingEnabled = crashReportingEnabled,
            latestVersionProvider = versionFetcher?.let { fetcher ->
                { (fetcher.fetch() as? UpdateFetchResult.Success)?.manifest?.version }
            },
        )
    }
    single<LanWebShare> { LanWebShareServer() }
    single<com.melanoxy.noteelus.data.lan.ComicLanHost> {
        if (System.getProperty(LAN_SWITCH) == "off" || System.getProperty(DRIVE_SWITCH) == "off") {
            com.melanoxy.noteelus.data.lan.UnavailableComicLanHost
        } else {
            com.melanoxy.noteelus.data.lan.ComicLanServer()
        }
    }
    single<com.melanoxy.noteelus.data.lan.ComicLanClient> {
        if (System.getProperty(LAN_SWITCH) == "off" || System.getProperty(DRIVE_SWITCH) == "off") {
            com.melanoxy.noteelus.data.lan.UnavailableComicLanClient
        } else {
            com.melanoxy.noteelus.data.lan.ComicLanHttpClient()
        }
    }
    single<com.melanoxy.noteelus.data.lan.ComicLanDiscovery> {
        if (System.getProperty(LAN_SWITCH) == "off" || System.getProperty(DRIVE_SWITCH) == "off") {
            com.melanoxy.noteelus.data.lan.UnavailableComicLanDiscovery
        } else {
            com.melanoxy.noteelus.data.lan.ComicLanUdpDiscovery()
        }
    }
    single<LanTransport> {
        if (System.getProperty(LAN_SWITCH) == "off" || System.getProperty(DRIVE_SWITCH) == "off") {
            UnavailableLanTransport
        } else {
            DesktopLanTransport(settings = get(), scope = get())
        }
    }
    single<com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform> {
        com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatformFactory.create()
    }
    single {
        com.melanoxy.noteelus.feature.capture.data.DesktopWebClipService(
            platform = get(),
            noteWriter = get(),
        )
    }
    single<com.melanoxy.noteelus.core.platform.WebClipRefresher> {
        if (System.getProperty(DRIVE_SWITCH) == "off") {
            com.melanoxy.noteelus.core.platform.UnavailableWebClipRefresher
        } else {
            com.melanoxy.noteelus.feature.capture.data.DesktopWebClipRefresher(
                platform = get(),
                webClipService = get(),
                noteRepository = get(),
                noteFiles = get(),
            )
        }
    }
    single<com.melanoxy.noteelus.data.lan.LanDirectDiskWriter> {
        com.melanoxy.noteelus.data.lan.DesktopLanDirectDiskWriter()
    }
}

private fun keysStayInMemory() = System.getProperty(KEY_STORE_SWITCH) == "memory"

// The device's key store under this service, or memory when the switch says so
private fun appKeyStore(service: String = NOTEE_KEYS_SERVICE): NoteeKeyStore =
    if (keysStayInMemory()) MemoryNoteeKeyStore() else desktopNoteeKeyStore(service = service)
