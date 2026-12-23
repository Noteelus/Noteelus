package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeNoteLink.NoteeNoteLinkState
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.screens.settings.SettingsSection
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_change_password
import noteelus.composeapp.generated.resources.container_encrypt
import noteelus.composeapp.generated.resources.container_lock
import noteelus.composeapp.generated.resources.container_remove_encryption
import noteelus.composeapp.generated.resources.container_unlock
import noteelus.composeapp.generated.resources.delete_locked_text
import noteelus.composeapp.generated.resources.delete_locked_title
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.settings_containers_at_close
import noteelus.composeapp.generated.resources.settings_trash_empty_message
import noteelus.composeapp.generated.resources.settings_trash_title
import noteelus.composeapp.generated.resources.trash_locked_line
import noteelus.composeapp.generated.resources.unlock_button
import noteelus.composeapp.generated.resources.unlock_title
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getPluralString
import com.melanoxy.noteelus.ui.components.items.vault.ExitQuestion
import com.melanoxy.noteelus.ui.components.items.vault.exitLinesOf
import com.melanoxy.noteelus.ui.components.items.vault.read
import noteelus.composeapp.generated.resources.copy_out_text
import noteelus.composeapp.generated.resources.move_out_title
import noteelus.composeapp.generated.resources.move_out_some
import noteelus.composeapp.generated.resources.move_out_text
import noteelus.composeapp.generated.resources.note_link_picker_title
import noteelus.composeapp.generated.resources.toolbar_note_link
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

private const val WAIT = 10_000L

// What the rest of the app shows of an encrypted container (docs/design/encrypted-containers.md, §4
// and §7): its row and its menus in the explorer, Supprimer while locked, the Corbeille's line,
// Réglages' row, a link's chip. Through the real screens, the vault with a cipher of a small count
class EncryptedContainerScreensTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val vault = checkNotNull(app.vault)
    private val viewModel = app.sharedComponentViewModel
    private val password = "pain-et-lait"

    @AfterTest
    fun close() = app.close()

    private fun text(value: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == value } == true }

    private suspend fun lockedContainer(name: String = "Coffre"): Pair<ContainerEntity, Long> {
        val containerId = app.noteRepository.createContainer(name)
        val noteId = app.noteRepository.createNote(NotePlace.Container(containerId), "Codes", "1234", Uuid.random().toString())
        vault.encrypt(containerId, password.toCharArray())
        assertTrue(vault.lock(containerId))
        return checkNotNull(app.noteRepository.getContainerById(containerId).first()) to noteId
    }

    private fun explorerScene(onTree: (Tree<ExplorerElement>) -> Unit) = TestScene {
        NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(viewModel.actionBarUiState) { onTree(it) } } }
    }

    // The menu's entries by the state of the container, the encryption's group before Supprimer
    @Test
    fun eachStateOfAContainerHasItsOwnMenu() = runBlocking<Unit> {
        val plainId = app.noteRepository.createContainer("Travail")
        val (locked, _) = lockedContainer()
        lateinit var tree: Tree<ExplorerElement>
        // Each menu in a scene of its own: a right click with a menu up goes to that menu
        suspend fun menuOf(row: String, isIt: (List<String>) -> Boolean): List<String> = explorerScene { tree = it }.use { screen ->
            app.waitUntil("the row $row", WAIT) { screen.boundsOf(text(row)) != null }
            val bounds = checkNotNull(screen.boundsOf(text(row)))
            screen.rightClickAt(bounds.center.x, bounds.center.y)
            var seen = emptyList<String>()
            val isShown = kotlinx.coroutines.withTimeoutOrNull(WAIT) {
                while (!isIt(screen.popupTexts.map { it.first }.also { seen = it })) kotlinx.coroutines.delay(20)
                true
            }
            assertTrue(isShown == true, "the menu of $row, seen: $seen")
            seen
        }
        val encrypt = getString(Res.string.container_encrypt)
        val unlock = getString(Res.string.container_unlock)

        assertEquals(
            listOf(unlock, getString(Res.string.container_change_password), getString(Res.string.container_remove_encryption), getString(Res.string.explorer_tool_delete)),
            menuOf("Coffre") { unlock in it }.filter { it in listOf(unlock, getString(Res.string.container_change_password), getString(Res.string.container_remove_encryption), getString(Res.string.explorer_tool_delete), getString(Res.string.explorer_tool_new_folder), getString(Res.string.explorer_tool_copy)) },
            "locked: nothing of what it holds",
        )
        val plain = menuOf("Travail") { encrypt in it }
        assertEquals(encrypt, plain[plain.indexOf(getString(Res.string.explorer_tool_delete)) - 1])

        vault.unlock(locked.id, password.toCharArray())
        app.waitUntil("open", WAIT) { app.noteRepository.getNotesTreeFlow().first().containers.none { it.isLocked } }
        explorerScene { tree = it }.use { screen ->
            app.waitUntil("the rows", WAIT) { screen.boundsOf(text("Coffre")) != null }
            val lock = getString(Res.string.container_lock)
            val row = checkNotNull(screen.boundsOf(text("Coffre")))
            screen.rightClickAt(row.center.x, row.center.y)
            app.waitUntil("the menu of the open container", WAIT) { lock in screen.popupTexts.map { it.first } }
            val open = screen.popupTexts.map { it.first }
            assertFalse(getString(Res.string.explorer_tool_copy) in open, "an encrypted container is not copied")
            val group = listOf(Res.string.container_lock, Res.string.container_change_password, Res.string.container_remove_encryption).map { getString(it) }
            val at = open.indexOf(group.first())
            assertEquals(group + getString(Res.string.explorer_tool_delete), open.subList(at, at + 4))
            assertTrue(plainId > 0)
        }
    }

    // A click on the locked row, or Enter on it, asks for its password and never makes it the open
    // place; once open, the row opens to what it holds
    @Test
    fun aClickOrEnterOnALockedRowAsksForItsPasswordThenTheRowOpens() = runBlocking<Unit> {
        val (locked, _) = lockedContainer()
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { screen ->
            app.waitUntil("the row", WAIT) { screen.boundsOf(text("Coffre")) != null }
            val row = checkNotNull(screen.boundsOf(text("Coffre")))
            screen.clickAt(row.center.x, row.center.y)
            app.waitUntil("Déverrouiller is asked", WAIT) { app.containerDialogs?.dialog?.value is ContainerDialog.Unlock }
            assertNull(app.selectedFolderId)
            assertNull(app.noteRepository.noteEditorSession.editorStateFlow.value.place, "the locked container is never the open place")
            app.containerDialogs?.dismiss()
            app.settle()

            screen.pressKey(Key.Enter)
            app.waitUntil("Enter asks too", WAIT) { app.containerDialogs?.dialog?.value is ContainerDialog.Unlock }
            val then = (app.containerDialogs?.dialog?.value as ContainerDialog.Unlock).then
            assertTrue(vault.unlock(locked.id, password.toCharArray()) == com.melanoxy.noteelus.data.vault.VaultAnswer.Done)
            app.containerDialogs?.finish(checkNotNull(app.containerDialogs?.dialog?.value), then)
            app.waitUntil("the row opens to its note", WAIT) {
                var isOpen = false
                app.ui { isOpen = tree.nodes.any { it.content.key == "c${locked.id}" && it is BranchNode && it.isExpanded } }
                isOpen && screen.boundsOf(text("Codes")) != null
            }
        }
    }

    // Supprimer of a locked container says nothing of what it holds and asks for no password
    @Test
    fun supprimerOfALockedContainerTellsNoCount() = runBlocking<Unit> {
        val (locked, noteId) = lockedContainer()
        val row = ContainerElement(locked.id, locked.name, emptyList(), locked, isLocked = true)
        app.ui { viewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(row)) }
        app.ui { viewModel.onActionClick(ActionBarAction.DeleteExplorerSelectedItem) }
        app.waitUntil("the question", WAIT) { app.noteeManager.dialogs.isNotEmpty() }
        val question = app.noteeManager.dialogs.last()
        assertEquals(Res.string.delete_locked_title, question.dialogTitleResourceId)
        assertEquals("Coffre", question.dialogTitleArgument)
        assertEquals(Res.string.delete_locked_text, question.dialogTextResourceId)
        app.confirmDialog()
        app.waitUntil("in the Corbeille", WAIT) { app.noteRepository.getAllContainersFlow().first().isEmpty() }
        // Its line stays in the Corbeille, and its password brings it back
        assertEquals(listOf("Coffre"), app.noteRepository.getLockedContainersFlow().first().map { it.name })
        assertTrue(noteId > 0)
    }

    // The Corbeille: one line per locked container, and Déverrouiller asks for its password; it is
    // not « vide » for it. Réglages' row keeps the minutes chosen
    @Test
    fun theCorbeillesLineAndReglagesRow() = runBlocking<Unit> {
        val (locked, _) = lockedContainer()
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    initialExpandedSections = setOf(SettingsSection.LOCK, SettingsSection.NOTES_AND_DATA),
                )
            }
        }.use { screen ->
            // Réglages' row first, higher up: scrolled from the top, it comes in at the bottom
            val atClose = getString(Res.string.settings_containers_at_close)
            app.waitUntil("the row", WAIT) { screen.allBoundsOf(text(atClose)).isNotEmpty() }
            screen.scrollIntoView(text(atClose))
            app.settle()
            screen.clickOn(text(atClose))
            app.waitUntil("kept, the segment at ${screen.boundsOf(text(atClose))}", WAIT) { vault.lockAfterMinutes == 0 }

            val trashTitle = getString(Res.string.settings_trash_title)
            screen.scrollIntoView(text(trashTitle))
            screen.clickOn(text(trashTitle))
            app.settle()

            val line = getString(Res.string.trash_locked_line, "Coffre")
            screen.scrollIntoView(text(line))
            app.waitUntil("the line", WAIT) { screen.boundsOf(text(line)) != null }
            assertNull(screen.boundsOf(text(getString(Res.string.settings_trash_empty_message))))
            screen.scrollIntoView(text(getString(Res.string.unlock_button)))
            screen.clickOn(text(getString(Res.string.unlock_button)))
            app.waitUntil("Déverrouiller is asked", WAIT) { (app.containerDialogs?.dialog?.value as? ContainerDialog.Unlock)?.container?.id == locked.id }
        }
    }

    // A ::note link to a note of a locked container: its label, « verrouillée », nothing of the
    // note; a tap asks for the password, then opens it
    @Test
    fun aLinkToALockedNoteSaysLockedThenOpensItOnceUnlocked() = runBlocking<Unit> {
        val containerId = app.noteRepository.createContainer("Coffre")
        val uuid = Uuid.random().toString()
        val lockedNote = app.noteRepository.createNote(NotePlace.Container(containerId), "Codes secrets", "| total |\n|---|\n| 42 |", uuid)
        vault.encrypt(containerId, password.toCharArray())
        assertTrue(vault.lock(containerId))
        val plain = app.noteRepository.createContainer("Travail")
        val from = app.noteRepository.createNote(NotePlace.Container(plain), "Voyage", "::note[Les codes]{codes=$uuid}\n", Uuid.random().toString())
        app.noteRepository.noteEditorSession.openNote(from)
        app.waitUntil("the chip says locked", WAIT) {
            app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().singleOrNull()?.uiState?.state == NoteeNoteLinkState.Locked
        }
        val chip = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single().uiState
        assertEquals("Les codes", chip.title)
        app.ui { checkNotNull(chip.onOpen).invoke() }
        app.waitUntil("Déverrouiller is asked", WAIT) { app.containerDialogs?.dialog?.value is ContainerDialog.Unlock }
        val dialog = app.containerDialogs?.dialog?.value as ContainerDialog.Unlock
        assertIs<com.melanoxy.noteelus.data.vault.VaultAnswer.Done>(vault.unlock(containerId, password.toCharArray()))
        app.containerDialogs?.finish(dialog, dialog.then)
        app.waitUntil("the note opens", WAIT) { app.openNoteId == lockedNote }
    }

    // Précédent and Suivant never come back to a note of a locked container
    @Test
    fun theHistoryForgetsTheNotesOfALockedContainer() = runBlocking<Unit> {
        val containerId = app.noteRepository.createContainer("Coffre")
        val secret = app.noteRepository.createNote(NotePlace.Container(containerId), "Codes secrets", "le texte du coffre", Uuid.random().toString())
        vault.encrypt(containerId, password.toCharArray())
        val plain = app.noteRepository.createContainer("Travail")
        val first = app.noteRepository.createNote(NotePlace.Container(plain), "Premier", "un", Uuid.random().toString())
        val last = app.noteRepository.createNote(NotePlace.Container(plain), "Dernier", "deux", Uuid.random().toString())
        val session = app.noteRepository.noteEditorSession
        session.openNote(first)
        session.openNote(secret)
        app.waitForEditorText("le texte du coffre")
        session.openNote(last)
        app.waitForEditorText("deux")
        assertTrue(vault.lock(containerId))
        // Not among the places Précédent, Suivant and a phone's Back count either: a button left
        // enabled by it alone would tell that a note of the locked container was read
        val kept = session.historyStateFlow.value.run { (back + listOfNotNull(current) + forward).map { it.noteId } }
        assertFalse(secret in kept, "the history still holds the note of the locked container")
        session.navigateBack()
        app.waitForEditorText("un")
        assertEquals(first, app.openNoteId, "Précédent passes the locked note over")
        session.navigateForward()
        app.waitForEditorText("deux")
        assertFalse(session.navigateForward())
        assertEquals(last, app.openNoteId)
    }

    // « Insérer » > Lier une note, through the toolbar: the notes of a locked container are not
    // offered, its row is, and asks for its password; once open the picker shows its notes
    @Test
    fun lierUneNoteOffersALockedContainerAsARowThatAsksForItsPassword() = runBlocking<Unit> {
        val (locked, noteId) = lockedContainer()
        val plain = app.noteRepository.createContainer("Travail")
        val from = app.noteRepository.createNote(NotePlace.Container(plain), "Voyage", "texte", Uuid.random().toString())
        app.noteRepository.noteEditorSession.openNote(from)
        app.waitForEditorText("texte")
        val linkItem = app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_note_link }
        app.ui { checkNotNull(linkItem.action).invoke() }
        app.waitUntil("the picker", WAIT) { app.noteeManager.dialogs.lastOrNull()?.dialogTitleResourceId == Res.string.note_link_picker_title }
        val picker = app.noteeManager.dialogs.last()
        TestScene { NoteeTheme { picker.additionalContent!!() } }.use { screen ->
            val row = getString(Res.string.trash_locked_line, "Coffre")
            app.waitUntil("the locked row", WAIT) { screen.boundsOf(text(row)) != null }
            assertNull(screen.boundsOf(text("Codes")), "a note of the locked container is offered")
            screen.clickOn(text(row))
            app.waitUntil("Déverrouiller is asked", WAIT) { (app.containerDialogs?.dialog?.value as? ContainerDialog.Unlock)?.container?.id == locked.id }
        }
        val dialog = app.containerDialogs?.dialog?.value as ContainerDialog.Unlock
        app.noteeManager.dialogs.clear()
        assertIs<com.melanoxy.noteelus.data.vault.VaultAnswer.Done>(vault.unlock(locked.id, password.toCharArray()))
        app.containerDialogs?.finish(dialog, dialog.then)
        app.waitUntil("the picker again", WAIT) { app.noteeManager.dialogs.lastOrNull()?.dialogTitleResourceId == Res.string.note_link_picker_title }
        TestScene { NoteeTheme { app.noteeManager.dialogs.last().additionalContent!!() } }.use { screen ->
            app.waitUntil("its note is offered", WAIT) { screen.boundsOf(text("Codes")) != null }
        }
        assertTrue(noteId > 0)
    }

    // The explorer's own search field: a locked container is found by its name only
    @Test
    fun theExplorersSearchFindsALockedContainerByItsNameOnly() = runBlocking<Unit> {
        lockedContainer()
        explorerScene { }.use { screen ->
            app.waitUntil("the row", WAIT) { screen.boundsOf(text("Coffre")) != null }
            val field = screen.textFields.first().second
            screen.clickAt(field.x, field.y)
            screen.typeText("Codes")
            app.waitUntil("the search ran", WAIT) { screen.boundsOf(text("Coffre")) == null }
            assertEquals(0, screen.allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains("1234") } }.size)
            repeat(5) { screen.pressKey(Key.Backspace) }
            screen.typeText("Cof")
            app.waitUntil("found by its name", WAIT) { screen.boundsOf(text("Coffre")) != null }
        }
    }

    // The questions at the border: all the notes leave, or some of them (since the owner's decision
    // of 14 November the exit's dialog, with the password: ExitPasswordFlowTest)
    @Test
    fun theQuestionsAtTheBorderCountTheNotesThatLeave() = runBlocking<Unit> {
        val coffre = ContainerEntity(id = 1, name = "Coffre", uuid = "c")
        fun exit(isCut: Boolean, notes: Int, outOf: Int) = ContainerDialog.Exit(coffre, ExitQuestion.ByHand(isCut, notes, outOf, null)) {}
        val all = exitLinesOf(exit(true, 3, 3))
        assertEquals(getPluralString(Res.plurals.move_out_text, 3, 3), all.text?.read())
        assertEquals(getString(Res.string.move_out_title, "Coffre"), all.title.read())
        val some = exitLinesOf(exit(true, 2, 5))
        assertEquals(getPluralString(Res.plurals.move_out_some, 2, 2, 5, "Coffre"), some.text?.read())
        assertEquals(getString(Res.string.copy_out_text), exitLinesOf(exit(false, 1, 1)).text?.read())
    }

    // App: the dialog shows over the screens, Esc closes it, and the app lock takes it away
    @Test
    fun theDialogShowsInTheAppAndEscClosesIt() = runBlocking<Unit> {
        val (locked, _) = lockedContainer()
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.containerDialogs?.unlock(locked)
            val title = getString(Res.string.unlock_title, "Coffre")
            app.waitUntil("shown", WAIT) { screen.texts.any { it.first == title } }
            app.waitUntil("the field has the focus", WAIT) { screen.focusedFieldText != null }
            screen.pressKey(Key.Escape)
            app.waitUntil("closed", WAIT) { app.containerDialogs?.dialog?.value == null && screen.texts.none { it.first == title } }
        }
    }

    // A sealed video or file stays out of open/ at first, decodes an unlocked video's preview poster
    // while keeping non-video files sealed until opened, plays on demand, and is stopped and wiped
    // when locking (and refuses to decode posters once locked)
    @Test
    fun aSealedVideoAndFileStaySealedUntilPlayedOrOpenedAndStopOnLock() = runBlocking<Unit> {
        val containerId = app.noteRepository.createContainer("Coffre")
        val noteId = app.noteRepository.createNote(NotePlace.Container(containerId), "Média", "texte", Uuid.random().toString())
        vault.encrypt(containerId, password.toCharArray())
        val uuid = checkNotNull(app.noteRepository.getContainerById(containerId).first()).uuid
        val videoStored = checkNotNull(vault.sealNewFile(noteId, "clip.mp4", byteArrayOf(1, 2, 3)))
        val pdfStored = checkNotNull(vault.sealNewFile(noteId, "ticket.pdf", byteArrayOf(4, 5, 6)))
        app.noteRepository.noteEditorSession.openNote(noteId)
        app.waitForEditorText("texte")
        val updated = "![Vidéo]($videoStored)\n\n![Ticket]($pdfStored)"
        app.noteRepository.noteEditorSession.edit(app.bufferId) { it.copy(text = updated) }
        app.waitUntil("the sealed attachments show in the pane", WAIT) {
            val items = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().map { it.uiState }
            items.any { state -> state.files.any { it.name == videoStored } } &&
                items.any { state -> state.files.any { it.name == pdfStored } }
        }
        val items = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().map { it.uiState }
        val videoUi = items.first { state -> state.files.any { it.name == videoStored } }
        val pdfUi = items.first { state -> state.files.any { it.name == pdfStored } }
        val videoFile = videoUi.files.single()
        val pdfFile = pdfUi.files.single()

        assertTrue(checkNotNull(vault.sealedFiles).openContainers().isEmpty(), "open/ starts empty")
        val expectedVideoOpen = checkNotNull(vault.sealedFiles).openFolder(uuid) / videoStored
        val expectedPdfOpen = checkNotNull(vault.sealedFiles).openFolder(uuid) / pdfStored

        val poster = assertNotNull(videoUi.posterOf(videoFile, 640), "unlocked sealed video decodes its preview poster")
        assertNotNull(poster.picture, "poster picture is present")
        // Read from the sealed bytes in memory: no clear copy is written for a poster
        assertEquals(listOf("stream:$videoStored" to 640), app.videoPlayer.posters.toList())
        assertFalse(expectedVideoOpen.toFile().exists(), "video stays sealed until played")
        assertFalse(expectedPdfOpen.toFile().exists(), "pdf stays sealed until opened")
        assertTrue(app.noteeManager.snackbars.isEmpty())

        app.ui { videoUi.onPlayOrPause(videoFile) }
        app.waitUntil("the sealed video opens on demand and plays", WAIT) {
            app.videoPlayer.playing == listOf("stream:$videoStored")
        }
        assertTrue(app.noteeManager.snackbars.isEmpty(), "playing a sealed video never says it is missing")

        app.ui { pdfUi.onOpen(pdfFile) }
        app.waitUntil("the sealed file opens on demand", WAIT) {
            app.fileOpener.opened.contains(expectedPdfOpen.toString())
        }
        assertTrue(app.noteeManager.snackbars.isEmpty(), "opening a sealed file never says it is missing")

        assertTrue(vault.lock(containerId))
        app.waitUntil("playback stops on lock", WAIT) { app.videoPlayer.loaded.single().isReleased }
        assertTrue(app.videoPlayer.playing.isEmpty())
        assertTrue(checkNotNull(vault.sealedFiles).openContainers().isEmpty(), "open/ is wiped on lock")
        assertNull(videoUi.posterOf(videoFile, 640), "locked container never decodes a poster")
        assertTrue(checkNotNull(vault.sealedFiles).openContainers().isEmpty(), "open/ stays empty while locked")
    }
}
