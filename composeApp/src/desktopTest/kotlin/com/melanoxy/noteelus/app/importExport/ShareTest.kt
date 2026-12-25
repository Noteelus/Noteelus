package com.melanoxy.noteelus.app.importExport

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.core.platform.ClipboardSharer
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.app.editor.RecordingNoteSharer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.share_connect_dialog_title
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Partager, from the click to what the share sheet, or the Mac's clipboard, is given
class ShareTest {

    // Called before the repository writes the text of a note, for a test to hold it there
    @Volatile
    private var beforeWrite: suspend (String) -> Unit = {}
    private val app = EditorTestApp(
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

    @Test
    fun connectSharedLinkDialogOpensEvenWithoutGoogleDriveSignIn() = runBlocking {
        app.close()
        val fakeDrive = com.melanoxy.noteelus.testing.core.FakeDrive()
        val unauthenticatedAuth = com.melanoxy.noteelus.core.drive.UnavailableDriveAuth()
        val driveApp = EditorTestApp(
            driveAuth = unauthenticatedAuth,
            sharedDriveServiceFactory = { db, repo, scope ->
                com.melanoxy.noteelus.data.drive.SharedDriveService(
                    auth = unauthenticatedAuth,
                    drive = com.melanoxy.noteelus.core.drive.DriveClient(
                        com.melanoxy.noteelus.core.drive.driveHttpClient(fakeDrive.engine()),
                        unauthenticatedAuth,
                    ),
                    database = db,
                    noteRepository = repo,
                    scope = scope,
                )
            },
        )
        try {
            driveApp.ui {
                driveApp.sharedComponentViewModel.onActionClick(ActionBarAction.OpenConnectSharedLinkDialog)
            }
            driveApp.waitUntil("connect dialog opens") { driveApp.noteeManager.dialogs.isNotEmpty() }
            val dialog = driveApp.noteeManager.dialogs.last()
            assertEquals(Res.string.share_connect_dialog_title, dialog.dialogTitleResourceId)
        } finally {
            driveApp.close()
        }
    }

    @Test
    fun publicDriveSharePublishesAndCopiesUrlAndRefusesEncryptedItems() = runBlocking {
        app.close()
        val fakeDrive = com.melanoxy.noteelus.testing.core.FakeDrive()
        val authorAuth = com.melanoxy.noteelus.testing.core.FakeDriveAuth()
        val client = com.melanoxy.noteelus.core.drive.DriveClient(
            com.melanoxy.noteelus.core.drive.driveHttpClient(fakeDrive.engine()),
            authorAuth,
        )
        lateinit var serviceRef: com.melanoxy.noteelus.data.drive.SharedDriveService
        val syncApp = EditorTestApp(
            withVault = true,
            driveAuth = authorAuth,
            sharedDriveServiceFactory = { db, repo, scope ->
                com.melanoxy.noteelus.data.drive.SharedDriveService(
                    auth = authorAuth,
                    drive = client,
                    database = db,
                    noteRepository = repo,
                    scope = scope,
                ).also { serviceRef = it }
            },
        )
        try {
            val (folder, notes) = syncApp.folder("Partage", "Ma note" to "Contenu public")
            val note = notes.single()
            // Sync note first to Drive using DriveSyncEngine so Drive sync row exists
            val syncService = com.melanoxy.noteelus.data.drive.DriveSyncService(
                auth = authorAuth,
                drive = client,
                dao = syncApp.database.driveDao(),
                session = syncApp.noteRepository.noteEditorSession,
                scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default),
            )
            syncService.syncNow()
            syncApp.ui { syncApp.clickNote(folder, note) }
            syncApp.waitForEditorText("Contenu public")

            syncApp.ui {
                syncApp.sharedComponentViewModel.onActionClick(ActionBarAction.ShareNotePublicly())
            }
            syncApp.waitUntil("public share url copied") {
                syncApp.noteSharer.shared.any { "noteelus://share/" in it.text }
            }
            val sharedUrl = syncApp.noteSharer.shared.last().text
            val manifestId = com.melanoxy.noteelus.data.drive.parseDriveFileId(sharedUrl)!!
            assertEquals(true, fakeDrive.isPubliclyReadable(manifestId))
            val busyMessages = kotlinx.coroutines.runBlocking {
                syncApp.noteeManager.busySnackbars.map { it.toTextString() }
            }
            kotlin.test.assertTrue(busyMessages.any { it == "Préparation du partage…" })
            kotlin.test.assertTrue(busyMessages.any { it == "Création du lien public…" })
            syncApp.waitUntil("busy state cleared after share") {
                syncApp.noteeManager.busySnackBarStateFlow.value == null &&
                    !syncApp.sharedComponentViewModel.actionBarUiState.isSharingPubliclyStateFlow.value &&
                    syncApp.sharedComponentViewModel.actionBarUiState.sharingExplorerKeyStateFlow.value == null
            }

            // Encrypted container is refused
            val sealedContainer = com.melanoxy.noteelus.core.database.entities.container.ContainerEntity(
                name = "Chiffré",
                isEncrypted = true,
            )
            val encryptedContainerId = syncApp.database.containerDao().insertLast(sealedContainer)
            val persisted = sealedContainer.copy(id = encryptedContainerId)
            val encElement = com.melanoxy.noteelus.feature.shell.explorer.ContainerElement(
                id = encryptedContainerId,
                name = persisted.name,
                children = emptyList(),
                containerEntity = persisted,
            )
            syncApp.ui {
                syncApp.sharedComponentViewModel.onActionClick(ActionBarAction.ShareExplorerElementPublicly(encElement))
            }
            syncApp.waitUntil("encrypted refusal snackbar") {
                syncApp.noteeManager.snackbars.any {
                    it.toTextString() == "Les éléments chiffrés ne peuvent pas être partagés publiquement."
                }
            }
            syncApp.waitUntil("busy state cleared after refusal") {
                syncApp.noteeManager.busySnackBarStateFlow.value == null &&
                    !syncApp.sharedComponentViewModel.actionBarUiState.isSharingPubliclyStateFlow.value &&
                    syncApp.sharedComponentViewModel.actionBarUiState.sharingExplorerKeyStateFlow.value == null
            }
            serviceRef.stopPublicSharing(com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE, note.id)
            assertEquals(false, fakeDrive.isPubliclyReadable(manifestId))

            // Both read-only and collaborative read/write share actions work cleanly from UI
            syncApp.ui {
                syncApp.sharedComponentViewModel.onActionClick(
                    ActionBarAction.ShareNotePublicly(com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE)
                )
            }
            syncApp.waitUntil("collaborative out share persisted") {
                runBlocking {
                    serviceRef.sharedOutFlow.firstOrNull()?.any {
                        it.accessMode == com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE
                    } == true
                }
            }
        } finally {
            syncApp.close()
        }
    }

    @Test
    fun universalShareWithAttachmentReportsUploadProgressAndCopiesFolderUrl() = runBlocking {
        app.close()
        val fakeDrive = com.melanoxy.noteelus.testing.core.FakeDrive()
        val authorAuth = com.melanoxy.noteelus.testing.core.FakeDriveAuth()
        val client = com.melanoxy.noteelus.core.drive.DriveClient(
            com.melanoxy.noteelus.core.drive.driveHttpClient(fakeDrive.engine()),
            authorAuth,
        )
        val storage = com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager()
        val storedPic = "22222222-3333-4444-5555-666666666666.png"
        storage.saveFileNamed(storedPic, byteArrayOf(7, 8, 9))
        val syncApp = EditorTestApp(
            withVault = false,
            driveAuth = authorAuth,
            fileStorageManager = storage,
            sharedDriveServiceFactory = { db, repo, scope ->
                com.melanoxy.noteelus.data.drive.SharedDriveService(
                    auth = authorAuth,
                    drive = client,
                    database = db,
                    noteRepository = repo,
                    scope = scope,
                    storage = storage,
                )
            },
        )
        try {
            val (folder, notes) = syncApp.folder("Partage", "Note PJ" to "Voir image\n![Plan]($storedPic)\n")
            val note = notes.single()
            syncApp.ui { syncApp.clickNote(folder, note) }
            syncApp.waitForEditorText("Voir image\n![Plan]($storedPic)\n")

            syncApp.ui {
                syncApp.sharedComponentViewModel.onActionClick(
                    ActionBarAction.ShareNotePublicly(
                        com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_UNIVERSAL
                    )
                )
            }
            syncApp.waitUntil("universal folder url copied") {
                syncApp.noteSharer.shared.any { "https://drive.google.com/drive/folders/" in it.text }
            }
            val busyMessages = syncApp.noteeManager.busySnackbars.map { it.toTextString() }
            kotlin.test.assertTrue(busyMessages.any { it == "Préparation du partage…" })
            kotlin.test.assertTrue(busyMessages.any { it == "Envoi des pièces jointes (1/1)…" })
            kotlin.test.assertTrue(busyMessages.any { it == "Création du lien public…" })
            syncApp.waitUntil("busy state cleared after universal share") {
                syncApp.noteeManager.busySnackBarStateFlow.value == null &&
                    !syncApp.sharedComponentViewModel.actionBarUiState.isSharingPubliclyStateFlow.value &&
                    syncApp.sharedComponentViewModel.actionBarUiState.sharingExplorerKeyStateFlow.value == null
            }
        } finally {
            syncApp.close()
        }
    }

    @Test
    fun discoveredUniversalShareShowsExplorerBadgeAndClearsWhenStoppedRemotely(): Unit = runBlocking {
        app.close()
        val fakeDrive = com.melanoxy.noteelus.testing.core.FakeDrive()
        val auth = com.melanoxy.noteelus.testing.core.FakeDriveAuth()
        val client = com.melanoxy.noteelus.core.drive.DriveClient(
            com.melanoxy.noteelus.core.drive.driveHttpClient(fakeDrive.engine()),
            auth,
        )
        lateinit var serviceRef: com.melanoxy.noteelus.data.drive.SharedDriveService
        val syncApp = EditorTestApp(
            withVault = false,
            driveAuth = auth,
            sharedDriveServiceFactory = { db, repo, scope ->
                com.melanoxy.noteelus.data.drive.SharedDriveService(
                    auth = auth,
                    drive = client,
                    database = db,
                    noteRepository = repo,
                    scope = scope,
                ).also { serviceRef = it }
            },
        )
        try {
            val (folder, notes) = syncApp.folder("Administratif", "Dégats des eaux" to "Constat")
            val note = notes.single()
            syncApp.userPreferencesRepository.setExplorerOpenFolderIds(setOf(folder.id), emptySet())

            // Simulate another device having published this note as a legacy universal Drive folder (no itemKind)
            val root = client.createFolder(
                com.melanoxy.noteelus.data.drive.DRIVE_ROOT_NAME,
                null,
                mapOf(com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_ROOT),
            )
            val exportsRoot = client.createFolder(
                com.melanoxy.noteelus.core.drive.DRIVE_PUBLIC_EXPORTS_NAME,
                root.id,
                mapOf(com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_ROOT),
            )
            val exportFolder = client.createFolder(
                "Dégats des eaux",
                exportsRoot.id,
                mapOf(
                    com.melanoxy.noteelus.core.drive.DRIVE_KIND to com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_FOLDER,
                    com.melanoxy.noteelus.core.drive.DRIVE_UUID to note.uuid,
                ),
            )

            com.melanoxy.noteelus.testing.core.TestScene {
                com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
                        com.melanoxy.noteelus.app.mainScreen.ExplorerContent(syncApp.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }.use { scene ->
                val hasSharedBadge: () -> Boolean = {
                    scene.boundsOf {
                        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)
                            ?.contains("Partagé publiquement") == true
                    } != null
                }
                syncApp.waitUntil("note row rendered without badge before reconcile") {
                    scene.boundsOf {
                        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                            ?.any { t -> t.text == "Dégats des eaux" } == true
                    } != null
                }
                kotlin.test.assertFalse(hasSharedBadge())

                serviceRef.refreshAllSharedOutManifests()
                syncApp.waitUntil("shared badge appears after Drive reconciliation") { hasSharedBadge() }

                // Removing the folder on Drive (stopped from another device) clears the badge on next sync
                client.delete(exportFolder.id)
                serviceRef.refreshAllSharedOutManifests()
                syncApp.waitUntil("shared badge disappears after remote stop") { !hasSharedBadge() }
            }
        } finally {
            syncApp.close()
        }
    }
}
