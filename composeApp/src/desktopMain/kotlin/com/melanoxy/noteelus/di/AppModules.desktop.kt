package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.AwtRecoveryKeyPrinter
import com.melanoxy.noteelus.ui.components.items.vault.RecoveryKeyPrinter
import com.melanoxy.noteelus.data.install.DesktopPhoneInstaller
import com.melanoxy.noteelus.data.install.PhoneInstaller
import com.melanoxy.noteelus.data.services.DesktopBackupFolder
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.services.ClipboardSharer
import com.melanoxy.noteelus.data.services.DesktopEmailComposer
import com.melanoxy.noteelus.data.services.EmailComposer
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.notee.NoteeApiFetcher
import io.ktor.client.engine.java.Java
import com.melanoxy.noteelus.data.services.noteeApiClient
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.desktopNoteeKeyStore
import com.melanoxy.noteelus.data.services.BrowserOpener
import com.melanoxy.noteelus.data.services.DesktopBrowserOpener
import com.melanoxy.noteelus.data.services.DesktopFileOpener
import com.melanoxy.noteelus.data.services.AwtSystemClipboard
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFileOpener
import com.melanoxy.noteelus.data.vault.SealedSoundPlayer
import com.melanoxy.noteelus.data.vault.SealedVideoPlayer
import com.melanoxy.noteelus.data.vault.SystemClipboard
import com.melanoxy.noteelus.data.services.DesktopPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.JavaFxSoundPlayer
import com.melanoxy.noteelus.data.services.MacAvSoundPlayer
import com.melanoxy.noteelus.data.services.PdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.DesktopMediaEditorEngine
import com.melanoxy.noteelus.data.services.JavaFxVideoPlayer
import com.melanoxy.noteelus.data.services.MacAvVideoPlayer
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.DesktopDriveAuth
import com.melanoxy.noteelus.data.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_ID
import com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_SECRET
import com.melanoxy.noteelus.data.drive.driveHttpClient
import com.melanoxy.noteelus.data.drive.DRIVE_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.services.MemoryNoteeKeyStore
import com.melanoxy.noteelus.data.services.NOTEE_KEYS_SERVICE
import org.koin.dsl.module
import com.melanoxy.noteelus.ui.components.fileDrop.AwtClipboardAttachments
import com.melanoxy.noteelus.ui.components.fileDrop.ClipboardAttachments
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.lock.LOCK_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.data.lock.MacSystemUnlock
import com.melanoxy.noteelus.data.lock.SystemUnlock
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.data.lock.UnavailableSystemUnlock
import com.melanoxy.noteelus.data.lock.WindowsSystemUnlock
import com.melanoxy.noteelus.data.vault.VAULT_BIOMETRIC_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.FileDeviceSettings
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.data.lan.DesktopLanTransport
import com.melanoxy.noteelus.data.lan.LAN_ROOM_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.lan.UnavailableLanTransport
import com.melanoxy.noteelus.data.services.CrashEventReporter
import com.melanoxy.noteelus.data.services.KtorCrashEventSender
import com.melanoxy.noteelus.data.services.NoOpCrashEventSender
import com.melanoxy.noteelus.data.services.crashEventHttpClient
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.DesktopAppUpdatePlatform
import com.melanoxy.noteelus.data.update.DisabledAppUpdatePlatform
import com.melanoxy.noteelus.data.update.KtorUpdateManifestFetcher
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.updateDownloadHttpClient
import com.melanoxy.noteelus.data.update.updateHttpClient
import com.melanoxy.noteelus.ui.screens.settings.getAppVersion
import java.io.File

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single<FileStorageManager> { FileStorageManagerImpl() }
    single<NoteSharer> { ClipboardSharer() }
    single<EmailComposer> { DesktopEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Java)) }
    single<NoteeKeyStore> { appKeyStore() }
    single<BackupFolder> { DesktopBackupFolder() }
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
        val store = if (inMemory) InMemoryLockStore() else desktopNoteeKeyStore(service = LAN_ROOM_KEYCHAIN_SERVICE)
        LanRoomKeyStore(store)
    }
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
    single<LanTransport> {
        if (System.getProperty(LAN_SWITCH) == "off" || System.getProperty(DRIVE_SWITCH) == "off") {
            UnavailableLanTransport
        } else {
            DesktopLanTransport(settings = get(), scope = get())
        }
    }
    single<com.melanoxy.noteelus.data.capture.DesktopCapturePlatform> {
        com.melanoxy.noteelus.data.capture.DesktopCapturePlatformFactory.create()
    }
    single {
        com.melanoxy.noteelus.data.capture.DesktopWebClipService(
            platform = get(),
            noteWriter = get(),
        )
    }
    single<com.melanoxy.noteelus.data.capture.WebClipRefresher> {
        if (System.getProperty(DRIVE_SWITCH) == "off") {
            com.melanoxy.noteelus.data.capture.UnavailableWebClipRefresher
        } else {
            com.melanoxy.noteelus.data.capture.DesktopWebClipRefresher(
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

// The system property that takes Drive out of this process: "off" for the self-test and the tests
const val DRIVE_SWITCH = "noteelus.drive"

// The system property that disables LAN discovery sockets for headless/isolated tests
const val LAN_SWITCH = "noteelus.lan"

// The system property that disables update checks for tests, self-test, demo, and perf runs
const val UPDATE_SWITCH = "noteelus.update"

// The system property that disables anonymous crash event uploads for tests, self-test, demo, and perf runs
const val CRASH_REPORT_SWITCH = "noteelus.crashReporting"

// The system property that disables native desktop notifications for tests, self-test, demo, and perf runs
const val NOTIFICATIONS_SWITCH = "noteelus.notifications"

// The system property that keeps every key of this process in memory: "memory" for the self-test,
// the tests and every app a test starts in a JVM of its own. Without it the api keys, the Drive
// sign-in and the lock would be read from the owner's keychain, which asks him for them when the
// process is not the app he installed
const val KEY_STORE_SWITCH = "noteelus.keystore"

private fun keysStayInMemory() = System.getProperty(KEY_STORE_SWITCH) == "memory"

// The device's key store under this service, or memory when the switch says so
private fun appKeyStore(service: String = NOTEE_KEYS_SERVICE): NoteeKeyStore =
    if (keysStayInMemory()) MemoryNoteeKeyStore() else desktopNoteeKeyStore(service = service)
