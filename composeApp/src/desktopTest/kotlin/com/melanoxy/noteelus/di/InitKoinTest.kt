package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.services.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.data.services.ClipboardSharer
import com.melanoxy.noteelus.data.services.FileKitPicker
import com.melanoxy.noteelus.data.services.FileKitSaver
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.DesktopFileOpener
import com.melanoxy.noteelus.data.services.DesktopPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.JavaFxSoundPlayer
import com.melanoxy.noteelus.data.services.JavaFxVideoPlayer
import com.melanoxy.noteelus.data.services.MacAvSoundPlayer
import com.melanoxy.noteelus.data.services.MacAvVideoPlayer
import com.melanoxy.noteelus.data.services.PdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.vault.SealedFileOpener
import com.melanoxy.noteelus.data.vault.SealedSoundPlayer
import com.melanoxy.noteelus.data.vault.SealedVideoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.FileDeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState

// The crash net as the app sets it up. CrashNetTest installs the thread handler itself, so only
// this test sees initKoin leave it out
class InitKoinTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()
    private val realDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    // Keeps the test away from the real application data folder, and the JVM as it was
    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
        assertTrue(FileStorageManagerImpl().getStoragePath().startsWith(home.path))
    }

    @AfterTest
    fun restore() {
        // What the crash had Koin create, to save the open note
        KoinPlatform.getKoinOrNull()?.run {
            getOrNull<CoroutineScope>()?.cancel()
            getOrNull<NoteeDatabase>()?.close()
        }
        stopKoin()
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun aCrashOnAnyThreadIsWrittenToTheLog() {
        // Stands for the handler the JVM had before, which the crash net hands the crash to
        val handedOver = CountDownLatch(1)
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> handedOver.countDown() }
        initKoin()

        Thread { throw IllegalStateException("boom on a thread") }.start()

        assertTrue(handedOver.await(10, TimeUnit.SECONDS), "The crash never reached the previous handler")
        val crashLog = File(FileStorageManagerImpl().getStoragePath(), CRASH_LOG_FILE_NAME)
        assertTrue(crashLog.isFile, "Nothing was written to $crashLog: initKoin left the crash net out")
        assertContains(crashLog.readText(), "boom on a thread")
    }

    // The tests bind a fake in its place: without this one, Télécharger would stop the app
    @Test
    fun aDownloadGoesToTheSystemSaveDialog() {
        initKoin()

        assertTrue(KoinPlatform.getKoin().get<FileSaver>() is FileKitSaver)
    }

    // « Animer les GIF » is kept out of the database, in a file beside it in the data folder: the
    // app's graph writes it there, where the tests' repositories keep it in memory
    @Test
    fun theSettingsOutOfTheDatabaseAreWrittenBesideIt() {
        initKoin()

        val koin = KoinPlatform.getKoin()
        assertTrue(koin.get<DeviceSettings>() is FileDeviceSettings)
        val file = File(FileStorageManagerImpl().getStoragePath(), "database/settings.properties")
        assertTrue(file.path.startsWith(home.path), "the settings at $file")
        assertTrue(!file.exists(), "written before any setting changed")
        runBlocking { koin.get<UserPreferencesRepository>().setAnimateGifs(false) }
        assertContains(file.readText(), "animateGifs=false")
        // Nothing left beside it by the write
        assertEquals(listOf("settings.properties"), file.parentFile.list().orEmpty().filter { it.startsWith("settings") })
    }

    // The same for Importer and the system open dialog
    @Test
    fun anImportComesFromTheSystemOpenDialog() {
        initKoin()

        assertTrue(KoinPlatform.getKoin().getOrNull<FilePicker>() is FileKitPicker)
    }

    // The same for Partager, which on the Mac copies to the clipboard
    @Test
    fun aShareGoesToTheClipboardOnTheMac() {
        initKoin()

        assertTrue(KoinPlatform.getKoin().getOrNull<NoteSharer>() is ClipboardSharer)
    }

    // A file chip opens the system's app, and a sound plays through javax.sound
    @Test
    fun theAttachmentsOpenAndPlayThroughTheDesktop() {
        initKoin()

        // A sealed file is opened into the open/ folder first, then the desktop's own opens or plays it
        assertTrue((KoinPlatform.getKoin().getOrNull<FileOpener>() as? SealedFileOpener)?.opener is DesktopFileOpener)
        val soundInner = (KoinPlatform.getKoin().getOrNull<SoundPlayer>() as? SealedSoundPlayer)?.player
        assertTrue(soundInner is MacAvSoundPlayer || soundInner is JavaFxSoundPlayer)
        val videoInner = (KoinPlatform.getKoin().getOrNull<VideoPlayer>() as? SealedVideoPlayer)?.player
        assertTrue(videoInner is MacAvVideoPlayer || videoInner is JavaFxVideoPlayer)
        val pdfInner = (KoinPlatform.getKoin().getOrNull<PdfDocumentRenderer>() as? com.melanoxy.noteelus.data.services.SealedPdfDocumentRenderer)?.renderer
        assertTrue(pdfInner is DesktopPdfDocumentRenderer)
    }

    // The sync the app starts at launch is built. In the tests Drive does not exist, whatever the
    // build's secret and whatever sign-in the keychain holds (noteelus.drive=off, set by Gradle):
    // a test must never reach the owner's Drive
    @Test
    fun driveSyncIsBuiltAndOffUntilTheSignInIs() {
        initKoin()

        val koin = KoinPlatform.getKoin()
        assertEquals(DriveAccount.NotSetUp, koin.get<DriveAuth>().account.value)
        val sync = koin.get<DriveSync>()
        runBlocking { sync.syncNow() }
        assertEquals(DriveSyncState.Off, sync.state.value)
    }

    @Test
    fun closingScopeWhileVaultStartupRunsDoesNotCrashOnLazyAppLock() {
        initKoin()

        val koin = KoinPlatform.getKoin()
        // Instantiate ContainerVault so its launch coroutine runs while AppLock has not yet been created
        koin.get<ContainerVault>()
        koin.get<CoroutineScope>().cancel()
        koin.get<NoteeDatabase>().close()
        stopKoin()

        assertNull(koin.getOrNullIfOpen<AppLock>())
        val crashLog = File(FileStorageManagerImpl().getStoragePath(), CRASH_LOG_FILE_NAME)
        assertFalse(crashLog.exists(), "Unexpected crash log after clean shutdown: ${if (crashLog.exists()) crashLog.readText() else ""}")
    }
}
