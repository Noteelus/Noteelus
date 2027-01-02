package com.melanoxy.noteelus.app.di

import com.melanoxy.noteelus.data.lan.UnavailableLanWebShare
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.data.agenda.AgendaReminderNotifier
import com.melanoxy.noteelus.data.agenda.CalendarApiClient
import com.melanoxy.noteelus.data.agenda.CalendarAuth
import com.melanoxy.noteelus.data.agenda.GoogleCalendarClient
import com.melanoxy.noteelus.data.agenda.GoogleTasksApiClient
import com.melanoxy.noteelus.data.agenda.GoogleTasksClient
import com.melanoxy.noteelus.data.agenda.WebCalendarAuth
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.data.drive.WebDriveAuth
import com.melanoxy.noteelus.core.platform.clearAllWebStreams
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.lan.LanDirectDiskWriter
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.lan.UnavailableLanDirectDiskWriter
import com.melanoxy.noteelus.data.lan.UnavailableLanTransport
import com.melanoxy.noteelus.core.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.notes.services.BackupFolder
import com.melanoxy.noteelus.core.platform.BrowserOpener
import com.melanoxy.noteelus.core.platform.CrashEventReporter
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.KtorApiFetcher
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.NoNoteeKeyStore
import com.melanoxy.noteelus.core.platform.NoOpBrowserOpener
import com.melanoxy.noteelus.core.platform.NoOpCrashEventSender
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.data.notes.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.app.services.WebAgendaReminderNotifier
import com.melanoxy.noteelus.app.services.WebEmailComposer
import com.melanoxy.noteelus.app.services.WebFileOpener
import com.melanoxy.noteelus.core.platform.WebFileStorageManager
import com.melanoxy.noteelus.app.services.WebMediaEditorEngine
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.UnsupportedComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.WebPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.WebSoundPlayer
import com.melanoxy.noteelus.core.platform.WebVideoPlayer
import com.melanoxy.noteelus.core.platform.noteeApiClient
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFileOpener
import com.melanoxy.noteelus.data.notes.vault.SealedSoundPlayer
import com.melanoxy.noteelus.data.notes.vault.SealedVideoPlayer
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.writeNativeRichClipboard
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import io.ktor.client.engine.js.Js
import org.koin.dsl.module
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCopyToClipboard(text: String): Unit = js(
    "(function() { try { if (navigator.clipboard && navigator.clipboard.writeText) navigator.clipboard.writeText(text).catch(function(){}); } catch (e) {} })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsReloadCleanSession(): Unit = js(
    "(function() { try { if (typeof window !== 'undefined' && window.location) window.location.reload(); } catch (e) {} })()"
)

private object NoOpWebBackupFolder : BackupFolder {
    override val isChosenByTheUser: Boolean = false
    override suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean = false
    override suspend fun list(folder: String?): List<String> = emptyList()
    override suspend fun delete(fileName: String, folder: String?) {}
}

private object WebClipboardSharer : NoteSharer {
    override val copiesToClipboard: Boolean = true
    override suspend fun shareText(subject: String, text: String) {
        jsCopyToClipboard(text)
    }
}

private class WebSystemClipboard : SystemClipboard {
    private var lastCopied: String? = null

    override fun text(): String? = lastCopied

    override fun clear() {
        lastCopied = null
        jsCopyToClipboard("")
    }

    override fun copy(text: String) {
        lastCopied = text
        jsCopyToClipboard(text)
    }

    override fun copyRich(text: String, html: String): Boolean {
        lastCopied = text
        return writeNativeRichClipboard(text, html)
    }
}

actual fun platformModule() = module {
    single { provideDatabaseBuilder() }
    single { WebFileStorageManager() }
    single<FileStorageManager> { get<WebFileStorageManager>() }
    single<NoteSharer> { WebClipboardSharer }
    single<EmailComposer> { WebEmailComposer() }
    single<NoteeApiFetcher> { KtorApiFetcher(noteeApiClient(Js)) }
    single<NoteeKeyStore> { NoNoteeKeyStore }
    single<BackupFolder> { NoOpWebBackupFolder }
    single<ComicExternalFolderAccess> { UnsupportedComicExternalFolderAccess }
    single<FileOpener> {
        val koinScope = this
        SealedFileOpener(WebFileOpener()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<BrowserOpener> { NoOpBrowserOpener }
    single<SystemClipboard> { WebSystemClipboard() }
    single<SoundPlayer> {
        val koinScope = this
        SealedSoundPlayer(WebSoundPlayer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<VideoPlayer> {
        val koinScope = this
        SealedVideoPlayer(WebVideoPlayer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<PdfDocumentRenderer> {
        val koinScope = this
        SealedPdfDocumentRenderer(WebPdfDocumentRenderer()) { koinScope.getOrNullIfOpen<ContainerVault>() }
    }
    single<MediaEditorEngine> { WebMediaEditorEngine() }
    single<DeviceSettings> { InMemoryDeviceSettings() }
    single { WebCalendarAuth(driveHttpClient(Js)) }
    single<CalendarAuth> { get<WebCalendarAuth>() }
    single<DriveAuth> {
        val koinScope = this
        WebDriveAuth(
            http = driveHttpClient(Js),
            onSignOutCleanup = {
                runCatching { clearAllWebStreams() }
                runCatching { koinScope.getOrNullIfOpen<ContainerVault>()?.lockAllUntilLocked() }
                runCatching { koinScope.getOrNullIfOpen<WebCalendarAuth>()?.clearAll() }
                runCatching { koinScope.getOrNullIfOpen<WebFileStorageManager>()?.wipeAll() }
                jsReloadCleanSession()
            },
        )
    }
    single { DriveClient(driveHttpClient(Js), get()) }
    single<CalendarApiClient> { GoogleCalendarClient(driveHttpClient(Js), get()) }
    single<GoogleTasksApiClient> { GoogleTasksClient(driveHttpClient(Js), get()) }
    single<AgendaReminderNotifier> { WebAgendaReminderNotifier() }
    single { AppLock(InMemoryLockStore(), get(), get()) }
    single { ComicHiddenLock(store = InMemoryLockStore(), scope = get(), appLock = getOrNull()) }
    single { LanRoomKeyStore(InMemoryLockStore()) }
    single {
        CrashEventReporter(
            sender = NoOpCrashEventSender,
            settings = get(),
            isAvailable = false,
            sendingEnabled = false,
        )
    }
    single<LanTransport> { UnavailableLanTransport }
    single<LanWebShare> { UnavailableLanWebShare }
    single<com.melanoxy.noteelus.data.lan.ComicLanHost> { com.melanoxy.noteelus.data.lan.UnavailableComicLanHost }
    single<com.melanoxy.noteelus.data.lan.ComicLanClient> { com.melanoxy.noteelus.data.lan.UnavailableComicLanClient }
    single<com.melanoxy.noteelus.data.lan.ComicLanDiscovery> { com.melanoxy.noteelus.data.lan.UnavailableComicLanDiscovery }
    single<LanDirectDiskWriter> { UnavailableLanDirectDiskWriter() }
}
