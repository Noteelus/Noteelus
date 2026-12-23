package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerDrop
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.exitLinesOf
import com.melanoxy.noteelus.ui.components.items.vault.read
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.export_not_encrypted
import com.melanoxy.noteelus.core.resources.snackbar_note_downloaded
import com.melanoxy.noteelus.core.resources.snackbar_paste_conflicts_first
import com.melanoxy.noteelus.core.resources.snackbar_paste_damaged
import com.melanoxy.noteelus.core.resources.snackbar_paste_no_room
import com.melanoxy.noteelus.core.resources.snackbar_paste_encrypted
import org.jetbrains.compose.resources.getString
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// The border of the encrypted containers through the explorer (lot K4): Couper and Coller, a drag
// and several rows selected ask what §5 says before anything moves (the password of a locked
// container, « Sortir de « Coffre » ? », « Copier hors de « Coffre » ? »), and Annuler moves
// nothing. The questions as the explorer asks them, and the explorer after a crossing, are drawn in
// both themes, at a desktop's and a phone's width, in French, into docs/design/encrypted-containers/k4
class BorderFlowTest {

    private val folder = File("build/test-pictures/encrypted-containers/k4").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val password = "pain-et-lait"
    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val viewModel = app.sharedComponentViewModel
    private val repository = app.noteRepository
    private val vault = checkNotNull(app.vault)

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = runBlocking<Unit> {
        try {
            // The rule of §3 after every test
            assertEquals(emptyList(), com.melanoxy.noteelus.testing.data.rowsBreakingTheRuleIn(app.database))
        } finally {
            Locale.setDefault(locale)
            app.close()
        }
    }

    private suspend fun container(name: String, color: ContainerColor, encrypted: Boolean = false): ContainerEntity {
        val id = repository.createContainer(name, color)
        if (encrypted) vault.encrypt(id, password.toCharArray())
        return checkNotNull(repository.getContainerById(id).first())
    }

    private suspend fun note(place: NotePlace, title: String): NoteEntity {
        val id = repository.createNote(place, title, "le texte de $title", Uuid.random().toString())
        return checkNotNull(repository.getNoteById(id).first())
    }

    private fun element(container: ContainerEntity, isLocked: Boolean = false) = ContainerElement(container.id, container.name, emptyList(), container, isLocked)
    private fun element(folder: FolderEntity) = FolderElement(folder.id, folder.name, emptyList(), folder)
    private fun element(note: NoteEntity, folder: FolderEntity? = null) = NoteElement(note.id, note.title, folder, note)

    private suspend fun click(action: ActionBarAction) {
        app.ui { viewModel.onActionClick(action) }
        app.settle()
    }

    private suspend fun placeOf(note: NoteEntity): Long? = app.database.sealedDao().note(note.id)?.let { row ->
        row.containerId ?: row.folderId?.let { app.database.sealedDao().folder(it)?.containerId }
    }

    private suspend fun titleOf(item: NoteeDialogBoxStateItem) = getString(checkNotNull(item.dialogTitleResourceId), item.dialogTitleArgument ?: "")

    private val dialogs get() = checkNotNull(app.containerDialogs)

    // The exit's question as the explorer asks it, with the password of the container left (the
    // owner's decision of 14 November: ExitPasswordFlowTest drives the dialog itself)
    private suspend fun exitAsked(): ContainerDialog.Exit {
        app.waitUntil("the exit's question is asked") { dialogs.dialog.value is ContainerDialog.Exit }
        return dialogs.dialog.value as ContainerDialog.Exit
    }

    private suspend fun titleOf(exit: ContainerDialog.Exit) = exitLinesOf(exit).title.read()

    private suspend fun textOf(exit: ContainerDialog.Exit) = exitLinesOf(exit).text?.read()

    // The password typed and confirmed, as the dialog does it
    private suspend fun answer(exit: ContainerDialog.Exit) {
        val pass = checkNotNull(vault.passToLeave(exit.container.id, password.toCharArray()).pass)
        dialogs.leaveWith(exit, exit.then, pass)
    }

    // ---- THE FLOWS ----

    // Couper a note of an open encrypted container, Coller onto a plain one: « Sortir de « Coffre » ? »
    // with its count; Annuler moves nothing, Sortir moves it
    @Test
    fun couperThenCollerOutAsksSortirAndAnnulerMovesNothing() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        click(ActionBarAction.ExplorerHighlightChanged(element(codes)))
        click(ActionBarAction.CutExplorerSelectedItem)
        click(ActionBarAction.ExplorerHighlightChanged(element(travail)))
        click(ActionBarAction.PasteExplorerSelectedItem)

        val asked = exitAsked()
        assertEquals("Sortir de « Coffre » ?", titleOf(asked))
        assertEquals("1 note ne sera plus chiffrée.", textOf(asked))
        assertEquals(coffre.id, placeOf(codes), "nothing moves before the answer")
        // Annuler closes the dialog and runs nothing: only Sortir with the password moves it
        dialogs.dismiss()
        app.settle()
        assertEquals(coffre.id, placeOf(codes), "Annuler moves nothing")
        click(ActionBarAction.PasteExplorerSelectedItem)
        answer(exitAsked())
        app.waitUntil("it moved") { placeOf(codes) == travail.id }
        assertEquals("le texte de Codes", checkNotNull(app.database.sealedDao().note(codes.id)).content)
    }

    // Several rows, some leaving: « 2 des 3 notes sortent de « Coffre » »
    @Test
    fun severalRowsSelectedAskOneQuestionThatCountsOnlyThoseLeaving() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val second = container("Second", ContainerColor.Green, encrypted = true)
        val a = note(NotePlace.Container(coffre.id), "Codes")
        val b = note(NotePlace.Container(coffre.id), "Banque")
        val c = note(NotePlace.Container(second.id), "Santé")
        app.noteeManager.dialogs.clear()
        val drop = ExplorerDrop.Into(element(travail))
        click(ActionBarAction.DropExplorerItems(listOf(element(a), element(b), element(c)), drop))
        val asked = exitAsked()
        assertEquals("Sortir de « Coffre » ?", titleOf(asked))
        // Two containers left: one question each, with its password and its own count
        assertEquals("2 des 3 notes sortent de « Coffre » et ne seront plus chiffrées.", textOf(asked))
        answer(asked)
        app.waitUntil("the second container's question") { (dialogs.dialog.value as? ContainerDialog.Exit)?.container?.id == second.id }
        val then = exitAsked()
        assertEquals("1 des 3 notes sort de « Second » et ne sera plus chiffrée.", textOf(then))
        assertEquals(coffre.id, placeOf(a), "nothing moves before every password is typed")
        answer(then)
        app.waitUntil("they moved") { listOf(a, b, c).all { placeOf(it) == travail.id } }

        // Back in, one of them to the second container: nothing leaves, nothing is asked
        app.noteeManager.dialogs.clear()
        val d = note(NotePlace.Container(travail.id), "Claire")
        click(ActionBarAction.DropExplorerItems(listOf(element(a), element(d)), ExplorerDrop.Into(element(coffre))))
        app.waitUntil("they went in") { placeOf(a) == coffre.id && placeOf(d) == coffre.id }
        assertTrue(app.noteeManager.dialogs.isEmpty())
        assertNull(dialogs.dialog.value, "into an encrypted container asks nothing more")
        val e = note(NotePlace.Container(coffre.id), "Mots de passe")
        click(ActionBarAction.DropExplorerItems(listOf(element(e), element(b)), ExplorerDrop.Into(element(travail))))
        val some = exitAsked()
        assertEquals("1 des 2 notes sort de « Coffre » et ne sera plus chiffrée.", textOf(some))
    }

    // Copier then Coller out: « Copier hors de « Coffre » ? »; the original stays sealed
    @Test
    fun copierThenCollerOutAsksCopierHors() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        click(ActionBarAction.ExplorerHighlightChanged(element(codes)))
        click(ActionBarAction.CopyExplorerSelectedItem)
        click(ActionBarAction.ExplorerHighlightChanged(element(travail)))
        click(ActionBarAction.PasteExplorerSelectedItem)
        val asked = exitAsked()
        assertEquals("Copier hors de « Coffre » ?", titleOf(asked))
        answer(asked)
        app.waitUntil("a copy is there") { repository.getNotesDirectlyInContainerFlow(travail.id).first().any { it.title == "Codes (copie)" } }
        assertEquals(coffre.id, placeOf(codes))
        assertNotNull(checkNotNull(app.database.sealedDao().note(codes.id)).sealedHead)
    }

    // A drop onto a locked container asks for its password and goes on once it is open; Annuler
    // moves nothing
    @Test
    fun aDropOntoALockedContainerAsksItsPasswordThenGoesOnAndAnnulerMovesNothing() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val claire = note(NotePlace.Container(travail.id), "Claire")
        vault.lock(coffre.id)
        val dialogs = checkNotNull(app.containerDialogs)

        click(ActionBarAction.DropExplorerItems(listOf(element(claire)), ExplorerDrop.Into(element(coffre, isLocked = true))))
        app.waitUntil("its password is asked") { dialogs.dialog.value is ContainerDialog.Unlock }
        dialogs.dismiss()
        app.settle()
        assertEquals(travail.id, placeOf(claire), "Annuler moves nothing")

        click(ActionBarAction.DropExplorerItems(listOf(element(claire)), ExplorerDrop.Into(element(coffre, isLocked = true))))
        app.waitUntil("its password is asked") { dialogs.dialog.value is ContainerDialog.Unlock }
        val unlock = assertIs<ContainerDialog.Unlock>(dialogs.dialog.value)
        assertEquals(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Done, vault.unlock(coffre.id, password.toCharArray()))
        dialogs.finish(unlock, unlock.then)
        app.waitUntil("it went in once open") { placeOf(claire) == coffre.id }
        assertNotNull(checkNotNull(app.database.sealedDao().note(claire.id)).sealedHead)
        assertNull(app.noteeManager.dialogs.lastOrNull()?.takeIf { titleOf(it).startsWith("Sortir") }, "nothing leaves, nothing is asked")
        assertNull(dialogs.dialog.value, "nothing leaves, nothing is asked")
        drawExplorer("4-explorer-after-a-drop-in")
    }

    // Télécharger of a note of an open encrypted container: the save step says the file will not be
    // encrypted, and says it again once saved; a plain note's says nothing of it
    @Test
    fun telechargerFromAnEncryptedContainerSaysTheFileWillNotBeEncrypted() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        val claire = note(NotePlace.Container(travail.id), "Claire")
        val line = "Ce fichier ne sera pas chiffré."

        app.noteRepository.noteEditorSession.openNote(codes.id)
        app.noteeManager.snackbars.clear()
        click(ActionBarAction.DownloadCurrentNote)
        app.waitUntil("it is saved") { app.fileSaver.files.isNotEmpty() }
        app.waitUntil("both lines are said") { app.noteeManager.snackbars.size >= 2 }
        val said = app.noteeManager.snackbars.map { it.toTextString() }
        assertEquals(line, said.first(), "as the save dialog opens")
        assertTrue(said.last().endsWith(line), said.last())
        assertEquals("le texte de Codes", app.fileSaver.files.single().bytes.decodeToString())

        app.noteRepository.noteEditorSession.openNote(claire.id)
        app.noteeManager.snackbars.clear()
        click(ActionBarAction.DownloadCurrentNote)
        app.waitUntil("it is saved") { app.fileSaver.files.size == 2 }
        app.settle()
        assertTrue(app.noteeManager.snackbars.map { it.toTextString() }.none { line in it })
    }

    // ---- THE PANE THROUGH A MOVE ----

    // The open note, a picture in it, dropped into an encrypted container and back: the pane takes
    // the picture where the note's new side keeps it, sealed and opened in memory, then from its plain
    // file again; what is typed while it is inside is sealed
    @Test
    fun theOpenNoteWithAPictureCrossesAndThePaneFindsThePictureOnItsNewSide() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        vault.filesDone(coffre.uuid)
        val files = checkNotNull(vault.files)
        // The plain files where the vault looks for them, as in the app
        app.fileStorageManager.folder = checkNotNull(files.plainFile("x").parent).toString()
        val bytes = ByteArray(40_000) { (it % 251).toByte() }
        val plainPath = app.fileStorageManager.saveFile("photo.png", bytes)
        val stored = File(plainPath).name
        val text = "avant\n\n![photo]($stored)\n"
        val id = repository.createNote(NotePlace.Container(travail.id), "Photo", text, Uuid.random().toString())
        val session = repository.noteEditorSession
        session.openNote(id)
        fun shown() = app.renderedItems.filterIsInstance<com.melanoxy.noteelus.ui.screens.composition.CompositionItem.Attachment>()
            .flatMap { it.uiState.files }.singleOrNull()?.path
        app.waitUntil("the pane shows the plain picture, it shows ${shown()}") { shown() == plainPath }

        val plainNote = checkNotNull(repository.getNoteById(id).first())
        click(ActionBarAction.DropExplorerItems(listOf(element(plainNote)), ExplorerDrop.Into(element(coffre))))
        app.waitUntil("it went in") { placeOf(plainNote) == coffre.id }
        val sealedPath = files.shownPath(coffre.uuid, stored)
        app.waitUntil("the pane shows the sealed picture, it shows ${shown()}") { shown() == sealedPath }
        assertTrue(vault.isSealedPath(sealedPath))
        assertTrue(bytes.contentEquals(vault.openPicture(sealedPath)))
        assertTrue(!File(plainPath).exists(), "its plain copy is gone")
        assertEquals(id, session.editorStateFlow.value.noteId, "it stays open")

        session.edit(session.editorStateFlow.value.bufferId) { it.copy(text = it.text + "dedans\n") }
        session.flush()
        val row = checkNotNull(app.database.sealedDao().note(id))
        assertEquals("", row.content)
        assertEquals(text + "dedans\n", repository.getNoteById(id).first()?.content)
        app.waitUntil("the pane still shows the sealed picture, it shows ${shown()}") { shown() == sealedPath }

        val sealedNote = checkNotNull(repository.getNoteById(id).first())
        click(ActionBarAction.DropExplorerItems(listOf(element(sealedNote)), ExplorerDrop.Into(element(travail))))
        val asked = exitAsked()
        assertEquals("Sortir de « Coffre » ?", titleOf(asked))
        answer(asked)
        app.waitUntil("it came out") { placeOf(sealedNote) == travail.id }
        app.waitUntil("the pane shows the plain picture again, it shows ${shown()}") { shown() == plainPath }
        assertTrue(bytes.contentEquals(File(plainPath).readBytes()))
        assertEquals(text + "dedans\n", checkNotNull(app.database.sealedDao().note(id)).content)
    }

    // ---- THE LINES ----

    // The lines the border and the exports say, drawn as the snackbar shows them: asserts nothing
    @Test
    fun theLinesOfTheBorderAreDrawn() = runBlocking<Unit> {
        val notEncrypted = getString(Res.string.export_not_encrypted)
        val saved = getString(Res.string.snackbar_note_downloaded)
        val lines = listOf(
            notEncrypted to false,
            "$saved. $notEncrypted" to true,
            getString(Res.string.snackbar_paste_conflicts_first) to false,
            getString(Res.string.snackbar_paste_damaged) to false,
            getString(Res.string.snackbar_paste_no_room) to false,
            getString(Res.string.snackbar_paste_encrypted) to false,
        )
        for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (800 to 620), "-phone" to (380 to 860))) {
            val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                Themed(mode, size.first, size.second) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = com.melanoxy.noteelus.core.designsystem.theme.MaxPadding, vertical = 12.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.End,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                    ) {
                        lines.forEach { (line, isSuccess) ->
                            com.melanoxy.noteelus.core.designsystem.components.CustomSnackbar(message = line, isSuccess = isSuccess)
                        }
                    }
                }
            }
            scene.use {
                scene.settle()
                write(scene, "5-lines$suffix-$theme")
            }
        }
    }

    // ---- THE PICTURES ----

    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val sizes = listOf("" to (800 to 600), "-phone" to (380 to 780))

    private fun write(scene: TestScene, name: String) {
        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(image, 0, 0, null)
            dispose()
        }
        ImageIO.write(rgb, "png", File(folder, "$name.png"))
    }

    private fun TestScene.settle() {
        repeat(4) { renderFrame(); Thread.sleep(150); clockMillis += 3_000 }
        renderFrame()
    }

    @Composable
    private fun Themed(mode: ThemeMode, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(widthDp.dp, heightDp.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    // The explorer as it is now, drawn in each theme and width
    private suspend fun drawExplorer(name: String) {
        app.userPreferencesRepository.setExplorerOpenFolderIds(emptySet(), repository.getAllContainersFlow().first().map { it.id }.toSet())
        for ((theme, mode) in themes) for ((suffix, size) in listOf("" to (300 to 300), "-phone" to (380 to 360))) {
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            val scene = TestScene((size.first * scale).toInt(), (size.second * scale).toInt(), scale) {
                Themed(mode, size.first, size.second) {
                    Column(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(8.dp)) {
                        ExplorerContent(viewModel.actionBarUiState)
                    }
                }
            }
            scene.use {
                app.settle()
                scene.settle()
                write(scene, "$name$suffix-$theme")
            }
        }
    }
}
