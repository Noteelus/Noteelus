package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.DriveSyncService
import com.melanoxy.noteelus.data.drive.FakeDrive
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.drive.SharedDriveService
import com.melanoxy.noteelus.data.drive.driveHttpClient
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_READER
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.services.ClipboardSharer
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteSharer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Partager, from the click to what the share sheet, or the Mac's clipboard, is given
class ShareTest {

    // Called before the repository writes the text of a note, for a test to hold it there
    @Volatile
    private var beforeWrite: suspend (String) -> Unit = {}
    private var app = EditorTestApp(
        autosaveDebounceMillis = 60_000, // only a flush writes the text
        repositoryNoteDao = { noteDao ->
            object : NoteDao by noteDao {
                override suspend fun updateContentNote(noteId: Long, content: String, updatedInstant: Long) {
                    beforeWrite(content)
                    noteDao.updateContentNote(noteId, content, updatedInstant)
                }
            }
        },
    )
    private val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    private var clipboardBefore: Transferable? = null
    private val realLocale = Locale.getDefault()
    private val realDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    // What a coroutine of the ViewModel threw, where no caller sees it
    private val uncaught = CopyOnWriteArrayList<Throwable>()

    @BeforeTest
    fun recordWhatIsThrownInFrench() {
        Locale.setDefault(Locale.FRANCE)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught += throwable }
    }

    @AfterTest
    fun restore() {
        app.close()
        clipboardBefore?.let { clipboard.setContents(it, null) }
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        Locale.setDefault(realLocale)
    }

    // The Mac's real clipboard, for a test to read back. What it held is put back after the test
    private fun useTheClipboard() {
        clipboardBefore = clipboard.getContents(null)
        app.noteSharer.passOnTo = ClipboardSharer()
    }

    private fun clickShare() = app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ShareCurrentNote) }

    private suspend fun sharedText(): RecordingNoteSharer.SharedText {
        app.waitUntil("a text is given to the share sheet") { app.noteSharer.shared.isNotEmpty() }
        return app.noteSharer.shared.single()
    }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    private suspend fun waitForSnackbar(text: String) {
        app.waitUntil("the snackbar says '$text', it says ${snackbars()}") { snackbars() == listOf(text) }
    }

    // A folder with one note, open in the editor, then the whole text typed over
    private suspend fun openNoteAndType(title: String, typed: String): Long {
        val (folder, notes) = app.folder("Dossier", title to "début")
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("début")
        app.type(typed)
        return notes.single().id
    }

    @Test
    fun aNoteIsSharedWithItsTitleAndTheKeysJustTyped() = runBlocking {
        val noteId = openNoteAndType("Idées: été/hiver", "début\r\nfin 🚀")

        clickShare()

        val shared = sharedText()
        assertEquals("Idées: été/hiver", shared.subject) // the title as it is, not a file name
        assertEquals("début\r\nfin 🚀", shared.text)
        // Saved on the way: the note in the app is the note shared
        assertEquals("début\r\nfin 🚀", app.databaseText(noteId))
        // The share sheet is on the screen: nothing more to say
        app.settle()
        assertEquals(emptyList(), snackbars())
    }

    // Keys typed while the save on the way is writing are in the editor, not yet in the database:
    // what is shared is what the editor holds once the save is done
    @Test
    fun keysTypedDuringTheSaveAreShared() = runBlocking {
        val writing = CompletableDeferred<Unit>()
        val written = CompletableDeferred<Unit>()
        beforeWrite = { content ->
            if (content == "début et") {
                writing.complete(Unit)
                written.await()
            }
        }
        openNoteAndType("Note", "début et")

        clickShare()
        writing.await() // the save holds in its write
        app.type("début et fin")
        written.complete(Unit)

        assertEquals("début et fin", sharedText().text)
    }

    // The save on the way makes a draft with text a note, so the subject is the note's title
    @Test
    fun aDraftWithTextIsSharedAsTheNoteItBecomes() = runBlocking {
        app.type("écrit sans note ouverte")

        clickShare()

        val shared = sharedText()
        assertEquals("Note 1", app.liveNotes().single().title)
        assertEquals("Note 1", shared.subject)
        assertEquals("écrit sans note ouverte", shared.text)
    }

    @Test
    fun onTheMacTheTextIsCopiedAsItIs() = runBlocking {
        useTheClipboard()
        openNoteAndType("Note", "début\r\nfin 🚀")

        clickShare()

        waitForSnackbar("Copié")
        assertEquals("début\r\nfin 🚀", clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test
    fun inEnglishTheMacSaysCopied() = runBlocking {
        Locale.setDefault(Locale.US)
        useTheClipboard()
        openNoteAndType("Note", "texte")

        clickShare()

        waitForSnackbar("Copied")
    }

    // Nothing to share: on the Mac, the clipboard keeps what it held
    @Test
    fun aBlankNoteIsNotSharedAndSaysSo() = runBlocking {
        openNoteAndType("Note", " \r\n\t ")

        clickShare()

        waitForSnackbar("Cette note est vide")
        assertEquals(emptyList(), app.noteSharer.shared.toList())
    }

    @Test
    fun anEmptyDraftIsNotSharedAndSaysSo() = runBlocking {
        clickShare()

        waitForSnackbar("Cette note est vide")
        assertEquals(emptyList(), app.noteSharer.shared.toList())
    }

    @Test
    fun aShareSheetThatCannotOpenSaysSo() = runBlocking {
        app.noteSharer.answer = { throw IllegalStateException("No window to show the share sheet") }
        openNoteAndType("Note", "texte")

        clickShare()

        waitForSnackbar("La note n'a pas pu être partagée")
        assertEquals(emptyList(), uncaught.toList())
    }

    private fun switchToDriveApp(withVault: Boolean = false): Triple<FakeDrive, FakeDriveAuth, DriveSyncService> {
        app.close()
        val drive = FakeDrive()
        val auth = FakeDriveAuth()
        val client = DriveClient(driveHttpClient(drive.engine()), auth)
        lateinit var syncService: DriveSyncService
        app = EditorTestApp(
            autosaveDebounceMillis = 60_000,
            driveAuth = auth,
            withVault = withVault,
            sharedDriveServiceFactory = { database, noteRepository, storage, scope ->
                syncService = DriveSyncService(
                    auth = auth,
                    drive = client,
                    dao = database.driveDao(),
                    session = noteRepository.noteEditorSession,
                    scope = scope,
                    storage = storage,
                    database = database,
                    settlesAtUnlock = false,
                )
                SharedDriveService(
                    auth = auth,
                    drive = client,
                    database = database,
                    noteRepository = noteRepository,
                    scope = scope,
                    storage = storage,
                    driveSync = { syncService },
                )
            },
        )
        return Triple(drive, auth, syncService)
    }

    @Test
    fun aConnectedDriveNoteCanBeSharedPubliclyAndRevoked() = runBlocking {
        val (drive, _, _) = switchToDriveApp()
        val (folder, notes) = app.folder("Dossier", "Partage" to "contenu public")
        val noteId = notes.single().id
        val noteUuid = notes.single().uuid
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("contenu public")

        app.ui {
            app.sharedComponentViewModel.onActionClick(
                ActionBarAction.ShareItemPublicly(SHARED_KIND_NOTE, noteId, SHARED_ROLE_READER)
            )
        }
        waitForSnackbar("Lien public (lecture seule) copié")

        val sharedOut = app.database.sharedDriveDao().sharedOut("", SHARED_KIND_NOTE, noteUuid)
        assertNotNull(sharedOut)
        assertEquals(SHARED_ROLE_READER, sharedOut.role)
        val remoteFile = drive.files.values.first { it.id == sharedOut.driveFileId }
        assertTrue(remoteFile.permissions.any { it.type == "anyone" && it.role == SHARED_ROLE_READER })
        assertTrue(app.noteSharer.shared.any { it.text == sharedOut.shareUrl })

        app.noteeManager.snackbars.clear()
        app.ui {
            app.sharedComponentViewModel.onActionClick(
                ActionBarAction.StopPublicSharing(SHARED_KIND_NOTE, noteId)
            )
        }
        waitForSnackbar("Partage public arrêté")
        assertNull(app.database.sharedDriveDao().sharedOut("", SHARED_KIND_NOTE, noteUuid))
        assertTrue(remoteFile.permissions.none { it.type == "anyone" })
    }

    @Test
    fun sharingAnEncryptedContainerPubliclyIsRefused() = runBlocking {
        switchToDriveApp(withVault = true)
        val containerId = app.noteRepository.createContainer("Coffre", ContainerColor.Blue)
        val vault = checkNotNull(app.vault)
        assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "mot-de-passe".toCharArray()))

        app.ui {
            app.sharedComponentViewModel.onActionClick(
                ActionBarAction.ShareItemPublicly(SHARED_KIND_CONTAINER, containerId, SHARED_ROLE_READER)
            )
        }
        waitForSnackbar("Les notes et conteneurs chiffrés ne peuvent pas être partagés publiquement")
        assertTrue(app.database.sharedDriveDao().allSharedOut().isEmpty())
    }

    @Test
    fun openConnectSharedLinkDialogTriggersDialogWhenDriveIsConnected() = runBlocking {
        switchToDriveApp()
        app.waitUntil("isDriveConnected becomes true") {
            app.sharedComponentViewModel.actionBarUiState.isDriveConnectedStateFlow.first()
        }

        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenConnectSharedLinkDialog) }
        app.waitUntil("connect shared link dialog opens") { app.noteeManager.dialogs.isNotEmpty() }
    }
}
