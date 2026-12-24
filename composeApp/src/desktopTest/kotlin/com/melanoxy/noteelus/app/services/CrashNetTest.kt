package com.melanoxy.noteelus.app.services

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.platform.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.core.platform.CRASH_LOG_MAX_BYTES
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.PENDING_CRASH_FILE_NAME
import com.melanoxy.noteelus.core.platform.PENDING_CRASH_MAX_BYTES
import com.melanoxy.noteelus.core.platform.readPendingCrashReport
import com.melanoxy.noteelus.data.notes.services.CrashNet
import com.melanoxy.noteelus.data.notes.services.chainUncaughtExceptionHandler
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.testing.core.FakeFolderDao
import com.melanoxy.noteelus.testing.core.FakeNoteDao
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.app.di.repositoryModule
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashNetTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()
    private val realDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val noteDao = FakeNoteDao()
    private val folderDao = FakeFolderDao(noteDao)
    private val session = NoteEditorSession(noteDao, folderDao, scope, 60_000) { AnnotatedString(it) }

    // Keeps the tests away from the real application data folder, and the JVM as it was
    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
        assertTrue(FileStorageManagerImpl().getStoragePath().startsWith(home.path))
    }

    @AfterTest
    fun restore() {
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        scope.cancel()
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    private val crashLog get() = File(FileStorageManagerImpl().getStoragePath(), CRASH_LOG_FILE_NAME)

    private suspend fun openNoteWithUnsavedText(text: String): Long {
        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Note", content = "saved"))
        session.openNote(noteId)
        session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue(text, TextRange(text.length)) }
        return noteId
    }

    // Runs a crash on a thread of its own, like the app would, and gives what reached the handler
    // that was there before
    private fun crashOnAThread(crash: Throwable): List<Throwable> {
        val handedOver = CopyOnWriteArrayList<Throwable>()
        val done = CountDownLatch(1)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            handedOver += throwable
            done.countDown()
        }
        chainUncaughtExceptionHandler(CrashNet(FileStorageManagerImpl()) { session })

        Thread { throw crash }.start()

        assertTrue(done.await(10, TimeUnit.SECONDS), "The crash never reached the previous handler")
        return handedOver
    }

    @Test
    fun aCrashIsWrittenToTheLogWithItsTimeAndStackTrace() {
        val crashNet = CrashNet(
            fileStorageManager = FileStorageManagerImpl(),
            appVersion = { "9.9.9" },
            systemSummary = { "TestOS 1.0 (x64), Java 21" },
        ) { session }

        crashNet.record(IllegalStateException("the first one"))
        crashNet.record(IllegalArgumentException("the second one"))

        val log = crashLog.readText()
        assertContains(log, Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}"""))
        assertContains(log, "Noteelus 9.9.9 — TestOS 1.0 (x64), Java 21")
        assertContains(log, "java.lang.IllegalStateException: the first one")
        assertContains(log, "at com.melanoxy.noteelus.app.services.CrashNetTest")
        assertTrue(log.indexOf("the first one") < log.indexOf("the second one"))
    }

    @Test
    fun theLogKeepsItsNewestCrashesAndStaysSmall() {
        val crashNet = CrashNet(FileStorageManagerImpl()) { session }

        repeat(300) { crashNet.record(IllegalStateException("crash number $it " + "x".repeat(1_000))) }

        val log = crashLog.readText()
        assertTrue(crashLog.length() <= CRASH_LOG_MAX_BYTES, "The log takes ${crashLog.length()} bytes")
        assertContains(log, "crash number 299 ")
        assertTrue("crash number 0 " !in log)
    }

    @Test
    fun aCrashSavesTheOpenNote() = runBlocking {
        val noteId = openNoteWithUnsavedText("typed just before the crash")

        CrashNet(FileStorageManagerImpl()) { session }.record(IllegalStateException("boom"))

        assertEquals("typed just before the crash", noteDao.note(noteId).content)
    }

    @Test
    fun aStuckDiskDoesNotHoldTheCrashBack() = runBlocking {
        openNoteWithUnsavedText("typed")
        noteDao.writeMillis += Long.MAX_VALUE

        // On a thread of its own, so that a save without a bound fails the test instead of hanging it
        val crashing = thread(isDaemon = true) {
            CrashNet(FileStorageManagerImpl()) { session }.record(IllegalStateException("boom"))
        }
        crashing.join(5_000)

        assertFalse(crashing.isAlive, "The crash is still waiting for the save")
        assertContains(crashLog.readText(), "boom")
    }

    @Test
    fun aLogThatCannotBeWrittenDoesNotStopTheSave() = runBlocking {
        val noteId = openNoteWithUnsavedText("typed")
        val fileStorageManager = InMemoryFileStorageManager()
        fileStorageManager.crashLogFailure = IllegalStateException("disk full")

        CrashNet(fileStorageManager) { session }.record(IllegalStateException("boom"))

        assertEquals("typed", noteDao.note(noteId).content)
    }

    @Test
    fun aSessionThatCannotBeReachedDoesNotStopTheLog() {
        val fileStorageManager = InMemoryFileStorageManager()

        CrashNet(fileStorageManager) { error("no session") }.record(IllegalStateException("boom"))

        assertContains(fileStorageManager.crashLog.single(), "boom")
    }

    @Test
    fun theSameCrashIsWrittenOnce() {
        val fileStorageManager = InMemoryFileStorageManager()
        val crashNet = CrashNet(fileStorageManager) { session }
        val crash = IllegalStateException("boom")

        crashNet.record(crash)
        crashNet.record(crash)

        assertEquals(1, fileStorageManager.crashLog.size)
    }

    @Test
    fun theThreadHandlerRecordsThenHandsTheCrashOver() = runBlocking {
        val noteId = openNoteWithUnsavedText("typed")
        val crash = IllegalStateException("boom")

        val handedOver = crashOnAThread(crash)

        assertEquals(listOf<Throwable>(crash), handedOver)
        assertContains(crashLog.readText(), "boom")
        assertEquals("typed", noteDao.note(noteId).content)
    }

    // The application scope of the app's own modules. One test only: Koin keeps the instances of
    // a single on the module itself, so a second test would get the scope this one cancels
    @Test
    fun aCrashOnTheApplicationScopeIsWrittenOnceAndStillEndsTheApp() {
        val database = inMemoryNoteeDatabase()
        val fileStorageManager = InMemoryFileStorageManager()
        val koin = koinApplication {
            modules(
                module {
                    single<FileStorageManager> { fileStorageManager }
                    // The vault of the encrypted containers seals through the database itself
                    single { database }
                    single { database.folderDao() }
                    single { database.noteDao() }
                    single { database.explorerOrderDao() }
                    single { database.trashDao() }
                    single { database.containerDao() }
                    single { database.spaceDao() }
                    single { database.userPreferencesDao() }
                },
                repositoryModule
            )
        }.koin
        val applicationScope = koin.get<CoroutineScope>()
        val handedOver = LinkedBlockingQueue<Throwable>()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> handedOver += throwable }

        // The coroutine handler on its own: it writes and the crash goes on
        val firstCrash = IllegalStateException("first")
        applicationScope.launch { throw firstCrash }

        assertEquals(firstCrash, handedOver.poll(10, TimeUnit.SECONDS))
        assertEquals(1, fileStorageManager.crashLog.size)
        assertContains(fileStorageManager.crashLog.single(), "first")

        // With the thread handler too, as in the app: still one entry, and the note is saved
        chainUncaughtExceptionHandler(koin.get())
        val noteEditorSession = koin.get<NoteRepository>().noteEditorSession
        val noteId = runBlocking {
            val folderId = database.folderDao().upsert(FolderEntity(name = "Folder"))
            val noteId = database.noteDao().upsert(NoteEntity(folderId = folderId, title = "Note", content = "saved"))
            noteEditorSession.openNote(noteId)
            noteId
        }
        noteEditorSession.edit(noteEditorSession.editorStateFlow.value.bufferId) { TextFieldValue("typed") }
        val secondCrash = IllegalStateException("second")
        applicationScope.launch { throw secondCrash }

        assertEquals(secondCrash, handedOver.poll(10, TimeUnit.SECONDS))
        assertEquals("typed", runBlocking { database.noteDao().getNoteById(noteId).first()?.content })
        assertEquals(null, handedOver.poll(500, TimeUnit.MILLISECONDS))
        assertEquals(2, fileStorageManager.crashLog.size)
        assertContains(fileStorageManager.crashLog.last(), "second")
        applicationScope.cancel()
        database.close()
    }

    // While an encrypted container is open a message may hold its text: the log keeps the classes,
    // the causes and the frames, never a message (docs/design/encrypted-containers.md, §3)
    @Test
    fun whileAContainerIsOpenTheLogKeepsTheClassesAndTheFramesButNoMessage() {
        val storage = InMemoryFileStorageManager()
        val net = CrashNet(storage, keepsNoMessage = { true }) { error("no session here") }
        net.record(IllegalStateException("le texte secret\nsur deux lignes", RuntimeException("cause secrète")))

        val log = storage.crashLog.single()
        kotlin.test.assertFalse("secr" in log, log)
        assertContains(log, "java.lang.IllegalStateException")
        assertContains(log, "Caused by: java.lang.RuntimeException")
        assertContains(log, "at com.melanoxy.noteelus.app.services.CrashNetTest")
    }

    // A message of several lines may hold a note's text, and a line of it may start as a frame
    // does: only « at <name>(<file>) » is a frame
    @Test
    fun aLineOfAMessageThatStartsLikeAFrameIsNotKept() {
        val storage = InMemoryFileStorageManager()
        val net = CrashNet(storage, keepsNoMessage = { true }) { error("no session here") }
        net.record(IllegalStateException("une ligne\n\tat midi le secret se dit\nat minuit aussi\nat com.evil.Fake(secret token here)\n... 3 more secrets"))

        val log = storage.crashLog.single()
        kotlin.test.assertFalse("midi" in log || "minuit" in log || "secrets" in log || "secret token" in log, log)
        assertContains(log, "java.lang.IllegalStateException")
        assertContains(log, "at com.melanoxy.noteelus.app.services.CrashNetTest")
    }

    @Test
    fun aCrashWritesAPendingReportWithMetadataAndRespectsKeepsNoMessage() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val net = CrashNet(
            fileStorageManager = storage,
            keepsNoMessage = { true },
            appVersion = { "1.2.3" },
            systemSummary = { "macOS 15.0 (aarch64)" },
        ) { error("no session here") }

        net.record(IllegalStateException("secret note content"))

        val pending = storage.readPendingCrashReport()!!
        assertContains(pending, "Noteelus 1.2.3 — macOS 15.0 (aarch64)")
        assertContains(pending, "java.lang.IllegalStateException")
        assertFalse("secret note content" in pending, pending)
        assertEquals(storage.crashLog.single(), pending)
    }

    @Test
    fun pendingCrashReportIsCappedAndKeepsOnlyTheLatestCrash() = runBlocking {
        val storage = FileStorageManagerImpl()
        val net = CrashNet(
            fileStorageManager = storage,
            appVersion = { "1.2.3" },
            systemSummary = { "TestOS" },
        ) { session }

        net.record(IllegalStateException("older crash"))
        net.record(IllegalArgumentException("latest crash " + "x".repeat(PENDING_CRASH_MAX_BYTES)))

        val pendingFile = File(storage.getStoragePath(), PENDING_CRASH_FILE_NAME)
        assertTrue(pendingFile.isFile)
        assertTrue(pendingFile.length() <= PENDING_CRASH_MAX_BYTES)
        val pending = storage.readPendingCrashReport()!!
        assertTrue("older crash" !in pending)
        assertContains(pending, "Noteelus 1.2.3 — TestOS")
        assertContains(pending, "latest crash ")
    }
}
