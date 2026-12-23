package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.PhoneWithKeyboard
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.data.notes.vault.ExitPass
import com.melanoxy.noteelus.data.notes.vault.ExitScope
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerDrop
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.components.items.vault.ExitQuestion
import com.melanoxy.noteelus.ui.components.items.vault.exitLinesOf
import com.melanoxy.noteelus.ui.components.items.vault.read
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

private const val WAIT = 10_000L

// The password at the exit of an encrypted container, by hand (the owner's decision of 14 November):
// each way out asks for the password of the container left, open or not, and moves nothing without
// it; the dialog's keys, its error line and the wait it shares with the unlock, the recovery key,
// two containers one after the other. The pictures go to docs/design/encrypted-containers/k7, both
// themes, a desktop's and a phone's width, in French
class ExitPasswordFlowTest {

    private val folder = File("build/test-pictures/encrypted-containers/k7").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()
    private val password = "pain-et-lait"
    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val viewModel = app.sharedComponentViewModel
    private val repository = app.noteRepository
    private val vault = checkNotNull(app.vault)
    private val dialogs = checkNotNull(app.containerDialogs)

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = runBlocking<Unit> {
        try {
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
    private fun element(note: NoteEntity) = NoteElement(note.id, note.title, null, note)

    private suspend fun click(action: ActionBarAction) {
        app.ui { viewModel.onActionClick(action) }
        app.settle()
    }

    private suspend fun placeOf(noteId: Long): Long? = app.database.sealedDao().note(noteId)?.let { row ->
        row.containerId ?: row.folderId?.let { app.database.sealedDao().folder(it)?.containerId }
    }

    private suspend fun exitAsked(): ContainerDialog.Exit {
        app.waitUntil("the exit's question is asked", WAIT) { dialogs.dialog.value is ContainerDialog.Exit }
        return dialogs.dialog.value as ContainerDialog.Exit
    }

    // The password typed as the dialog does it: the pass, then what asked for it goes on
    private suspend fun answer(exit: ContainerDialog.Exit, typed: String = password): VaultAnswer {
        val given = vault.passToLeave(exit.container.id, typed.toCharArray())
        given.pass?.let { dialogs.leaveWith(exit, exit.then, it) }
        return given.answer
    }

    // ---- EACH WAY OUT ASKS, AND MOVES NOTHING WITHOUT THE RIGHT PASSWORD ----

    // Couper and Coller, a drag, Déplacer of a selection, several rows, a folder, Copier: each asks the
    // exit's question while the container is open; Annuler and a wrong password move nothing, the
    // right one moves it
    @Test
    fun everyWayOutAsksThePasswordOfTheOpenContainerAndMovesNothingWithoutIt() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val ways = listOf<Pair<String, suspend (NoteEntity) -> Unit>>(
            "couper et coller" to { note ->
                click(ActionBarAction.ExplorerHighlightChanged(element(note)))
                click(ActionBarAction.CutExplorerSelectedItem)
                click(ActionBarAction.ExplorerHighlightChanged(element(travail)))
                click(ActionBarAction.PasteExplorerSelectedItem)
            },
            "un glisser" to { note -> click(ActionBarAction.DropExplorerItems(listOf(element(note)), ExplorerDrop.Into(element(travail)))) },
            "Déplacer" to { note ->
                click(ActionBarAction.SetExplorerSelection(setOf(element(note).key)))
                click(ActionBarAction.MoveExplorerSelectionInto(element(travail)))
            },
        )
        for ((way, start) in ways) {
            val note = note(NotePlace.Container(coffre.id), "Codes ($way)")
            start(note)
            val asked = exitAsked()
            assertEquals("Sortir de « Coffre » ?", exitLinesOf(asked).title.read(), way)
            dialogs.dismiss()
            app.settle()
            assertEquals(coffre.id, placeOf(note.id), "$way: Annuler moves nothing")

            start(note)
            val again = exitAsked()
            assertIs<VaultAnswer.Wrong>(answer(again, "pas le bon"), way)
            app.settle()
            assertEquals(coffre.id, placeOf(note.id), "$way: a wrong password moves nothing")
            // No way to try faster here than at the unlock: the right password waits too
            assertIs<VaultAnswer.Waiting>(vault.passToLeave(coffre.id, password.toCharArray()).answer, way)
            Thread.sleep(1_100)
            assertEquals(VaultAnswer.Done, answer(again), way)
            app.waitUntil("$way: it moved", WAIT) { placeOf(note.id) == travail.id }
            assertEquals("le texte de Codes ($way)", checkNotNull(app.database.sealedDao().note(note.id)).content)
        }

        // A folder, and several rows: one question, counted
        val dossierId = repository.createFolder(FolderEntity(name = "Dossier", containerId = coffre.id))
        val dossier = checkNotNull(app.database.sealedDao().folder(dossierId))
        val inIt = note(NotePlace.Folder(dossierId), "Dedans")
        val alone = note(NotePlace.Container(coffre.id), "Seule")
        val plain = note(NotePlace.Container(travail.id), "Claire")
        val shownFolder = checkNotNull(vault.foldersOf(listOf(dossier)).single())
        click(ActionBarAction.DropExplorerItems(listOf(element(shownFolder), element(alone), element(plain)), ExplorerDrop.Into(element(travail))))
        val rows = exitAsked()
        assertEquals("2 des 3 notes sortent de « Coffre » et ne seront plus chiffrées.", exitLinesOf(rows).text?.read())
        dialogs.dismiss()
        app.settle()
        assertEquals(coffre.id, placeOf(inIt.id))
        click(ActionBarAction.DropExplorerItems(listOf(element(shownFolder), element(alone), element(plain)), ExplorerDrop.Into(element(travail))))
        answer(exitAsked())
        app.waitUntil("they moved", WAIT) { placeOf(inIt.id) == travail.id && placeOf(alone.id) == travail.id }

        // Copier: the original stays sealed, the copy comes once the password is typed
        val kept = note(NotePlace.Container(coffre.id), "Gardée")
        click(ActionBarAction.ExplorerHighlightChanged(element(kept)))
        click(ActionBarAction.CopyExplorerSelectedItem)
        click(ActionBarAction.ExplorerHighlightChanged(element(travail)))
        click(ActionBarAction.PasteExplorerSelectedItem)
        val copy = exitAsked()
        assertEquals("Copier hors de « Coffre » ?", exitLinesOf(copy).title.read())
        dialogs.dismiss()
        app.settle()
        assertTrue(repository.getNotesDirectlyInContainerFlow(travail.id).first().none { it.title == "Gardée (copie)" })
        click(ActionBarAction.PasteExplorerSelectedItem)
        answer(exitAsked())
        app.waitUntil("a copy is there", WAIT) { repository.getNotesDirectlyInContainerFlow(travail.id).first().any { it.title == "Gardée (copie)" } }
        assertNotNull(checkNotNull(app.database.sealedDao().note(kept.id)).sealedHead)
    }

    // The border itself refuses a row leaving without a pass, whoever asks (a call that crosses
    // straight away), and a pass is spent once, for its container only, and goes with the lock
    @Test
    fun theBorderRefusesWithoutAPassAndAPassIsSpentOnceForItsContainerOnly() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val second = container("Second", ContainerColor.Green, encrypted = true)
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        val to = NotePlace.Container(travail.id)
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteNote(codes.id, to, isCut = true, copySuffix = "(copie)"))
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteNote(codes.id, to, isCut = false, copySuffix = "(copie)"))
        // A drop beside a row (a drag), a folder, an empty folder: the same check, no pass no move
        // (the review: each was alive when the border skipped it for that kind of row)
        val claireBeside = note(to, "À côté")
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteNote(codes.id, to, isCut = true, copySuffix = "(copie)", beside = com.melanoxy.noteelus.core.database.model.ExplorerNeighbour(claireBeside.id, isAfter = true)), "a drag")
        val dossier = repository.createFolder(FolderEntity(name = "Dossier", containerId = coffre.id))
        note(NotePlace.Folder(dossier), "Dedans")
        val vide = repository.createFolder(FolderEntity(name = "Vide", containerId = coffre.id))
        for (folder in listOf(dossier, vide)) for (isCut in listOf(true, false)) {
            assertEquals(PasteOutcome.PasswordFirst, repository.pasteFolder(folder, isCut = isCut, copySuffix = "(copie)", containerId = travail.id), "a folder, cut $isCut")
        }
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteFolder(dossier, isCut = true, copySuffix = "(copie)", containerId = travail.id, beside = com.melanoxy.noteelus.core.database.model.ExplorerNeighbour(claireBeside.id, isAfter = false)), "a folder dragged")
        assertNotNull(checkNotNull(app.database.sealedDao().note(codes.id)).sealedHead)
        val ofSecond = checkNotNull(vault.passToLeave(second.id, password.toCharArray()).pass)
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteNote(codes.id, to, isCut = true, copySuffix = "(copie)", exits = listOf(ofSecond)), "another container's pass")
        val pass = checkNotNull(vault.passToLeave(coffre.id, password.toCharArray()).pass)
        assertEquals(PasteOutcome.Pasted, repository.pasteNote(codes.id, NotePlace.Container(second.id), isCut = true, copySuffix = "(copie)", exits = listOf(pass)), "between")
        val other = note(NotePlace.Container(coffre.id), "Autre")
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteNote(other.id, to, isCut = true, copySuffix = "(copie)", exits = listOf(pass)), "spent once")
        val back = note(NotePlace.Container(second.id), "Retour")
        val beforeLock = checkNotNull(vault.passToLeave(second.id, password.toCharArray()).pass)
        vault.lock(second.id)
        vault.unlock(second.id, password.toCharArray())
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteNote(back.id, to, isCut = true, copySuffix = "(copie)", exits = listOf(beforeLock)), "gone with the lock")
        // Into an encrypted container: nothing more than before
        val claire = note(to, "Claire")
        assertEquals(PasteOutcome.Pasted, repository.pasteNote(claire.id, NotePlace.Container(coffre.id), isCut = true, copySuffix = "(copie)"))
    }

    // A pass is for the rows its question was asked for (the review of the password at the exit): a
    // wider paste, or a folder that gained a note since its question, moves nothing with it
    @Test
    fun aPassMovesOnlyTheRowsItWasAskedForAndNoMoreNotes() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        val autre = note(NotePlace.Container(coffre.id), "Autre")
        val to = NotePlace.Container(travail.id)
        suspend fun passFor(row: PastedRow, notes: Int) = checkNotNull(vault.passToLeave(coffre.id, password.toCharArray(), ExitScope(setOf(row), notes)).pass)
        val wider = RowsPaste(listOf(PastedRow.Note(codes.id), PastedRow.Note(autre.id)), true, to, null, null)
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteAcross(wider, "(copie)", listOf(passFor(PastedRow.Note(codes.id), 1))), "a wider paste")
        for (kept in listOf(codes, autre)) assertNotNull(checkNotNull(app.database.sealedDao().note(kept.id)).sealedHead, "${kept.title} left")
        val dossier = repository.createFolder(FolderEntity(name = "Dossier", containerId = coffre.id))
        note(NotePlace.Folder(dossier), "Dedans")
        val asked = passFor(PastedRow.Folder(dossier), 1)
        val since = note(NotePlace.Folder(dossier), "Arrivée depuis")
        val folderOut = RowsPaste(listOf(PastedRow.Folder(dossier)), true, null, travail.id, null)
        assertEquals(PasteOutcome.PasswordFirst, repository.pasteAcross(folderOut, "(copie)", listOf(asked)), "a folder that gained a note")
        assertNotNull(checkNotNull(app.database.sealedDao().note(since.id)).sealedHead)
        assertEquals(PasteOutcome.Pasted, repository.pasteNote(codes.id, to, isCut = true, copySuffix = "(copie)", exits = listOf(passFor(PastedRow.Note(codes.id), 1))), "the rows it was asked for")
    }

    // The dialog itself: the first field focused, Enter confirms, a wrong password says so in the
    // line that keeps its room and waits, the unlock then waits as long (one count), Esc cancels
    @Test
    fun theDialogsKeysItsErrorLineAndTheWaitSharedWithTheUnlock() = runBlocking<Unit> {
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val given = mutableListOf<ExitPass>()
        scene(800, 600, ThemeMode.Light).use { screen ->
            dialogs.askToLeave(coffre, ExitQuestion.ByHand(isCut = true, notes = 1, outOf = 1, into = null)) { given += it }
            app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
            screen.settle()
            screen.typeText("pas le bon")
            screen.pressKey(Key.Enter)
            app.waitUntil("the error line", WAIT) { screen.texts.any { it.first.startsWith("Mot de passe incorrect") } }
            assertTrue(given.isEmpty())
            assertNotNull(vault.waitsUntil(coffre.uuid), "the wait is the unlock's")
            // One count: the unlock itself waits after a wrong password at the exit
            vault.lock(coffre.id)
            assertIs<VaultAnswer.Waiting>(vault.unlock(coffre.id, password.toCharArray()))
            Thread.sleep(1_100)
            assertEquals(VaultAnswer.Done, vault.unlock(coffre.id, password.toCharArray()))
            screen.typeText(password)
            screen.pressKey(Key.Enter)
            app.waitUntil("the pass", WAIT) { given.size == 1 }
            assertNull(dialogs.dialog.value)

            dialogs.askToLeave(coffre, ExitQuestion.ByHand(isCut = true, notes = 1, outOf = 1, into = null)) { given += it }
            app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
            screen.settle()
            screen.pressKey(Key.Escape)
            app.waitUntil("Esc closes it", WAIT) { dialogs.dialog.value == null }
            assertEquals(1, given.size)
        }
    }

    // « Utiliser la clé de secours », as at the unlock: the key, a new password, then the pass
    @Test
    fun theRecoveryKeyGivesThePassAsThePasswordDoes() = runBlocking<Unit> {
        val travail = container("Travail", ContainerColor.Blue)
        val id = repository.createContainer("Coffre", ContainerColor.Violet)
        val recovery = (vault.encrypt(id, password.toCharArray()) as com.melanoxy.noteelus.data.notes.vault.Encryption.Encrypted).recoveryKey
        val coffre = checkNotNull(repository.getContainerById(id).first())
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        click(ActionBarAction.DropExplorerItems(listOf(element(codes)), ExplorerDrop.Into(element(travail))))
        val asked = exitAsked()
        dialogs.useRecoveryKey(asked.container, toChange = false, atTheExit = asked.then)
        val shown = assertIs<ContainerDialog.Recovery>(dialogs.dialog.value)
        assertNotNull(shown.atTheExit)
        val exit = vault.passWithRecoveryKey(coffre.id, recovery, "un nouveau mot".toCharArray())
        assertEquals(VaultAnswer.Done, exit.answer)
        dialogs.leaveWith(shown, checkNotNull(shown.atTheExit), checkNotNull(exit.pass))
        app.waitUntil("it moved", WAIT) { placeOf(codes.id) == travail.id }
        // The new password is the one now
        assertNotNull(vault.passToLeave(coffre.id, "un nouveau mot".toCharArray()).pass)
    }

    // Between two encrypted containers: a locked target asks its own password first (its unlock),
    // then the source's question with its password; « Déplacer de « Coffre » vers « Second » ? »
    @Test
    fun betweenTwoEncryptedContainersTheTargetOpensFirstThenTheSourcesPasswordIsAsked() = runBlocking<Unit> {
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val second = container("Second", ContainerColor.Green, encrypted = true)
        val codes = note(NotePlace.Container(coffre.id), "Codes")
        vault.lock(second.id)
        click(ActionBarAction.DropExplorerItems(listOf(element(codes)), ExplorerDrop.Into(element(second, isLocked = true))))
        app.waitUntil("the target's unlock", WAIT) { dialogs.dialog.value is ContainerDialog.Unlock }
        val unlock = dialogs.dialog.value as ContainerDialog.Unlock
        assertEquals(second.id, unlock.container.id)
        assertEquals(VaultAnswer.Done, vault.unlock(second.id, password.toCharArray()))
        dialogs.finish(unlock, unlock.then)
        val asked = exitAsked()
        assertEquals(coffre.id, asked.container.id)
        assertEquals("Déplacer de « Coffre » vers « Second » ?", exitLinesOf(asked).title.read())
        assertEquals("1 note quitte « Coffre » : elle ne s'ouvrira plus qu'avec le mot de passe de « Second ».", exitLinesOf(asked).text?.read())
        assertEquals(coffre.id, placeOf(codes.id))
        answer(asked)
        app.waitUntil("it moved", WAIT) { placeOf(codes.id) == second.id }
    }

    // A phone with its keyboard up (the owner's Pixel 6a, as PixelPassDialogsTest): the exit's field
    // whole above the keyboard, the dialog scrolled to it
    @Test
    fun onAPhoneWithItsKeyboardUpTheExitsFieldIsInSight() = runBlocking<Unit> {
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val second = container("Second", ContainerColor.Green, encrypted = true)
        TestScene(411, 914) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(411.dp, 914.dp)) {
                NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).then(PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 363))) {
                        ContainerDialogHost(dialogs, null)
                    }
                }
            }
        }.use { screen ->
            dialogs.askToLeave(coffre, ExitQuestion.ByHand(isCut = true, notes = 3, outOf = 3, into = second)) {}
            app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
            repeat(3) { screen.renderFrame(); Thread.sleep(200); screen.clockMillis += 5_000 }
            val field = checkNotNull(screen.allBoundsOf { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.EditableText) != null }.singleOrNull())
            assertTrue(field.height >= 55f && field.top >= 50f && field.bottom <= 914f - 363f, "the field is out of sight: $field")
        }
    }

    // ---- THE PICTURES ----

    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val sizes = listOf("" to (800 to 600), "-phone" to (380 to 780))

    private fun scene(width: Int, height: Int, mode: ThemeMode) = TestScene((width * scale).toInt(), (height * scale).toInt(), scale) {
        Themed(mode, width, height) { ContainerDialogHost(dialogs, null) }
    }

    // The exit's question in each of its forms, the wrong password and its wait, and the question that
    // follows a move out made elsewhere. Asserts nothing
    @Test
    fun theExitsQuestionsAreDrawn() = runBlocking<Unit> {
        val coffre = container("Coffre", ContainerColor.Violet, encrypted = true)
        val second = container("Second", ContainerColor.Green, encrypted = true)
        val questions = listOf(
            "1-exit-one-note" to ExitQuestion.ByHand(isCut = true, notes = 1, outOf = 1, into = null),
            "2-exit-some-notes" to ExitQuestion.ByHand(isCut = true, notes = 2, outOf = 5, into = null),
            "3-exit-copy" to ExitQuestion.ByHand(isCut = false, notes = 1, outOf = 1, into = null),
            "4-exit-between" to ExitQuestion.ByHand(isCut = true, notes = 3, outOf = 3, into = second),
            "6-exit-here-too" to ExitQuestion.Elsewhere(notes = 2),
            "6-exit-here-too-whole" to ExitQuestion.Elsewhere(notes = 7, isWhole = true),
        )
        for ((theme, mode) in themes) for ((suffix, size) in sizes) {
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            scene(size.first, size.second, mode).use { screen ->
                for ((name, question) in questions) {
                    dialogs.askToLeave(coffre, question) {}
                    app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
                    screen.hoverAt(1f, 1f)
                    screen.settle()
                    write(screen, "$name$suffix-$theme")
                    dialogs.close()
                    app.settle()
                }
                // A wrong password and its wait
                dialogs.askToLeave(coffre, questions.first().second) {}
                app.waitUntil("the field", WAIT) { screen.textFields.size == 1 }
                screen.settle()
                screen.typeText("pas le bon")
                screen.pressKey(Key.Enter)
                app.waitUntil("the error line", WAIT) { screen.texts.any { it.first.startsWith("Mot de passe incorrect") } }
                screen.typeText("enc")
                screen.renderFrame()
                screen.hoverAt(1f, 1f)
                screen.renderFrame()
                write(screen, "5-exit-wrong-wait$suffix-$theme")
                dialogs.close()
                // The count of wrong tries starts again for the next pictures: once its wait is over,
                // the right password (else the next questions drew « Réessayez dans 2 s. », 4 s…)
                Thread.sleep(1_100)
                var reset = false
                var tries = 0
                while (!reset && tries++ < 80) {
                    reset = vault.passToLeave(coffre.id, password.toCharArray()).pass != null
                    if (!reset) Thread.sleep(250)
                }
                assertTrue(reset, "the wait never ended")
                app.settle()
            }
        }
    }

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
}
