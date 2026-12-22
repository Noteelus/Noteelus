package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.agenda.AgendaReminderNotifier
import com.melanoxy.noteelus.data.agenda.CalendarApiClient
import com.melanoxy.noteelus.data.agenda.CalendarAuth
import com.melanoxy.noteelus.data.agenda.GoogleCalendarClient
import com.melanoxy.noteelus.data.agenda.GoogleTasksApiClient
import com.melanoxy.noteelus.data.agenda.GoogleTasksClient
import com.melanoxy.noteelus.data.agenda.WebCalendarAuth
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.WebDriveAuth
import com.melanoxy.noteelus.data.drive.clearAllWebStreams
import com.melanoxy.noteelus.data.drive.driveHttpClient
import com.melanoxy.noteelus.data.lan.LanDirectDiskWriter
import com.melanoxy.noteelus.data.lan.LanRoomKeyStore
import com.melanoxy.noteelus.data.lan.LanTransport
import com.melanoxy.noteelus.data.lan.UnavailableLanDirectDiskWriter
import com.melanoxy.noteelus.data.lan.UnavailableLanTransport
import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.BackupFolder
import com.melanoxy.noteelus.data.services.BrowserOpener
import com.melanoxy.noteelus.data.services.CrashEventReporter
import com.melanoxy.noteelus.data.services.EmailComposer
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.KtorApiFetcher
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.NoNoteeKeyStore
import com.melanoxy.noteelus.data.services.NoOpBrowserOpener
import com.melanoxy.noteelus.data.services.NoOpCrashEventSender
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.PdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.WebAgendaReminderNotifier
import com.melanoxy.noteelus.data.services.WebEmailComposer
import com.melanoxy.noteelus.data.services.WebFileOpener
import com.melanoxy.noteelus.data.services.WebFileStorageManager
import com.melanoxy.noteelus.data.services.WebMediaEditorEngine
import com.melanoxy.noteelus.data.services.WebPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.WebSoundPlayer
import com.melanoxy.noteelus.data.services.WebVideoPlayer
import com.melanoxy.noteelus.data.services.noteeApiClient
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFileOpener
import com.melanoxy.noteelus.data.vault.SealedSoundPlayer
import com.melanoxy.noteelus.data.vault.SealedVideoPlayer
import com.melanoxy.noteelus.data.vault.SystemClipboard
import com.melanoxy.noteelus.notee.NoteeApiFetcher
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
    single<LanDirectDiskWriter> { UnavailableLanDirectDiskWriter() }
}
