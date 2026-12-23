package com.melanoxy.noteelus.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.matching
import com.melanoxy.noteelus.data.repository.noteRepository.EditKind
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerElementsOf
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.EncryptionAction
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.noteLinkChoicesOf
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.cipher.RecoveryKeyReading
import com.melanoxy.noteelus.ui.components.items.vault.formatRecoveryKeyLines
import com.melanoxy.noteelus.ui.components.items.vault.groupedKey
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.components.fileTree.matchesExplorerQuery
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.change_password_done
import noteelus.composeapp.generated.resources.decrypt_done
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.encrypt_continue
import noteelus.composeapp.generated.resources.encrypt_done
import noteelus.composeapp.generated.resources.encrypt_title
import noteelus.composeapp.generated.resources.lock_change_button
import noteelus.composeapp.generated.resources.lock_passwords_differ
import noteelus.composeapp.generated.resources.lock_wait
import noteelus.composeapp.generated.resources.lock_wrong_password
import noteelus.composeapp.generated.resources.recovery_copied
import noteelus.composeapp.generated.resources.recovery_copy
import noteelus.composeapp.generated.resources.recovery_enter_label
import noteelus.composeapp.generated.resources.recovery_group_wrong
import noteelus.composeapp.generated.resources.recovery_kept
import noteelus.composeapp.generated.resources.recovery_print
import noteelus.composeapp.generated.resources.recovery_save
import noteelus.composeapp.generated.resources.recovery_title
import noteelus.composeapp.generated.resources.recovery_wrong
import noteelus.composeapp.generated.resources.recovery_wrong_length
import noteelus.composeapp.generated.resources.remove_encryption_button
import noteelus.composeapp.generated.resources.unlock_button
import noteelus.composeapp.generated.resources.unlock_title
import noteelus.composeapp.generated.resources.unlock_use_recovery
import noteelus.composeapp.generated.resources.container_lock_refused
import org.jetbrains.compose.resources.getString
import com.melanoxy.noteelus.data.vault.VaultAnswer
import kotlin.test.assertIs
import noteelus.composeapp.generated.resources.container_try_again_in
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import noteelus.composeapp.generated.resources.dialog_box_confirm_delete
import noteelus.composeapp.generated.resources.dialog_box_title_delete_note
import noteelus.composeapp.generated.resources.dialog_box_text_delete_note
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// Long enough for a busy machine: each wait ends as soon as what it waits for is there
private const val WAIT = 10_000L

// The dialogs of an encrypted container through the real App (docs/design/encrypted-containers.md,
// §7): typed and clicked as the owner does, the vault with a cipher of a small count behind them.
// Nothing reaches a real clipboard, a printer or a save dialog
class EncryptedContainerDialogsTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val vault = checkNotNull(app.vault)
    private val password = "pain-et-lait"
    // What the container holds: none of it may be on the screen while it is locked
    private val marker = "lait-chiffré-4242"
    private val noteTitle = "Ordonnance-7731"
    private val folderName = "Médecin-5520"

    @AfterTest
    fun close() = app.close()

    // ---- THE CONTAINER ----

    private suspend fun containerWithANote(): Pair<ContainerEntity, Long> {
        val containerId = app.noteRepository.createContainer("Coffre")
        val folderId = app.noteRepository.createFolder(FolderEntity(name = folderName, containerId = containerId))
        val noteId = app.noteRepository.createNote(NotePlace.Folder(folderId), noteTitle, "le texte $marker", Uuid.random().toString())
        return checkNotNull(app.noteRepository.getContainerById(containerId).first()) to noteId
    }

    private suspend fun current(container: ContainerEntity) = checkNotNull(app.noteRepository.getContainerById(container.id).first())

    private fun ask(container: ContainerEntity, action: EncryptionAction) =
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ContainerEncryption(container, action)) }

    private suspend fun encrypted(container: ContainerEntity): ContainerEntity {
        app.waitUntil("App listens to the events", WAIT) { app.noteeManager.isListenedTo }
        return current(container)
    }

    // ---- WHAT THE OWNER DOES ----

    private fun scene() = TestScene { App(AppConfiguration(800.dp, 600.dp)) }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun TestScene.shows(text: String) = texts.any { it.first == text }

    private fun TestScene.showsStartingWith(text: String) = texts.any { it.first.startsWith(text) }

    // Every node of every layer that holds the text in any of its properties
    private fun TestScene.nodesHolding(text: String): Int =
        allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains(text) } }.size

    private fun TestScene.clickText(text: String) {
        val bounds = allBoundsOf(hasText(text))
        check(bounds.isNotEmpty()) { "No « $text » on the screen" }
        clickAt(bounds.last().center.x, bounds.last().center.y)
    }

    // A button of the dialog, enabled or not
    private fun TestScene.button(label: String): Rect? = allBoundsOf { node ->
        node.config.contains(SemanticsActions.OnClick) && node.children.any(hasText(label))
    }.lastOrNull()

    private fun TestScene.isEnabled(label: String): Boolean = allBoundsOf { node ->
        node.config.contains(SemanticsActions.OnClick) && !node.config.contains(SemanticsProperties.Disabled) && node.children.any(hasText(label))
    }.isNotEmpty()

    // Clicks in the field there, then types. Counted from the end: a dialog's fields come last
    private suspend fun TestScene.typeInField(fromTheEnd: Int, text: String) {
        val center = textFields.reversed()[fromTheEnd].second
        clickAt(center.x, center.y)
        typeText(text)
        app.waitUntil("the field shows what was typed", WAIT) { textFields.reversed()[fromTheEnd].first.length >= text.length }
    }

    // Empties the field the way a person does once he has the caret at its end: Backspace, held.
    // Backspace only deletes what is before the caret, so the caret has to be at the end and seen
    // there first. A click does not promise it: the field's second click is a double click, which
    // selects a word, and in a long text (the recovery key's) even a single click at the field's
    // middle lands inside the text. Whether the keys that followed took the caret where the click
    // had put it, or found it still at the end, depended on a frame: half the keys, or all of the
    // text after the caret, stayed in the field when a frame came before the first one (under
    // load). So the field takes the focus the way a tap gives it (nothing selects, nothing moves),
    // and the keys wait for the caret at the end of the text
    private suspend fun TestScene.clearField(fromTheEnd: Int) {
        val length = textFields.reversed()[fromTheEnd].first.length
        // The field by its place among the fields, not by where it was seen: the dialog may have
        // moved a little since
        var seen = 0
        val place = textFields.size - 1 - fromTheEnd
        requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null && seen++ == place }
        app.waitUntil("the caret at the end of the field", WAIT) { focusedFieldSelection == TextRange(length, length) }
        repeat(60) { pressKey(Key.Backspace) }
        app.waitUntil("the field is empty", WAIT) { textFields.reversed()[fromTheEnd].first.isEmpty() }
    }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    // Chiffrer, its first two steps, the key read off the screen: the container sealed
    private suspend fun TestScene.encryptThroughTheDialog(container: ContainerEntity): String {
        ask(container, EncryptionAction.Encrypt)
        app.waitUntil("step 1", WAIT) { shows(getString(Res.string.encrypt_title, container.name)) }
        typeInField(1, password)
        typeInField(0, password)
        val continuer = getString(Res.string.encrypt_continue)
        app.waitUntil("Continuer once both match", WAIT) { isEnabled(continuer) }
        clickText(continuer)
        app.waitUntil("step 2", WAIT) { shows(getString(Res.string.recovery_title)) }
        val key = shownKey()
        toggles.first { it.first == ToggleableState.Off }.second.let { clickAt(it.x, it.y) }
        app.waitUntil("Continuer once the box is ticked", WAIT) { isEnabled(continuer) }
        clickText(continuer)
        app.waitUntil("the encryption done", WAIT) { snackbars().contains(getString(Res.string.encrypt_done, container.name)) }
        return key
    }

    // The 8 groups as step 2 shows them, two lines of four
    private fun TestScene.shownKey(): String {
        val group = "[0-9A-Z]{5}"
        val shown = texts.map { it.first }.first { Regex("^$group(-$group){3}\n$group(-$group){3}$").matches(it) }
        return shown.replace('\n', '-')
    }

    private suspend fun TestScene.unlockThroughTheDialog(container: ContainerEntity, with: String) {
        app.waitUntil("Déverrouiller", WAIT) { shows(getString(Res.string.unlock_title, container.name)) }
        typeInField(0, with)
        pressKey(Key.Enter)
    }

    // ---- THE TESTS ----

    // Step 1 accepts any non-empty matching password (no minimum length rule); step 2 shows the key once,
    // Continuer waiting for the box; Annuler there encrypts nothing and wipes the key it made
    @Test
    fun chiffrerWaitsForItsRulesAndAnnulerAtTheKeyEncryptsNothing() = runBlocking<Unit> {
        val (container, noteId) = containerWithANote()
        scene().use { screen ->
            encrypted(container)
            ask(container, EncryptionAction.Encrypt)
            app.waitUntil("step 1", WAIT) { screen.shows(getString(Res.string.encrypt_title, "Coffre")) }
            val continuer = getString(Res.string.encrypt_continue)
            screen.typeInField(1, "court")
            screen.typeInField(0, "court")
            app.waitUntil("short password is allowed", WAIT) { screen.isEnabled(continuer) }
            screen.clearField(1)
            screen.clearField(0)
            screen.typeInField(1, password)
            screen.typeInField(0, "$password-x")
            app.waitUntil("why it waits", WAIT) { screen.shows(getString(Res.string.lock_passwords_differ)) }
            assertFalse(screen.isEnabled(continuer))
            screen.clearField(0)
            screen.typeInField(0, password)
            app.waitUntil("both match", WAIT) { screen.isEnabled(continuer) }
            screen.clickText(continuer)

            app.waitUntil("step 2", WAIT) { screen.shows(getString(Res.string.recovery_title)) }
            assertNotNull(screen.shownKey())
            assertFalse(screen.isEnabled(continuer), "Continuer waits for the box")
            assertFalse(current(container).isEncrypted, "nothing is sealed before the key is put away")
            screen.clickText(getString(Res.string.dialog_box_dismiss_button))
            app.waitUntil("the dialog is gone", WAIT) { !screen.shows(getString(Res.string.recovery_title)) }
            app.settle()
            assertFalse(current(container).isEncrypted)
            assertEquals(noteTitle, app.noteDao.getNoteById(noteId).first()?.title)
        }
    }

    // Step 2's buttons: Copier puts the key in the clipboard (emptied two minutes later), Enregistrer
    // writes a .txt with the key and the container's name and never the password, Imprimer gives one
    // page to the print dialog. Then the container is sealed, and stays open
    @Test
    fun theRecoveryKeyIsCopiedSavedAndPrintedThenTheContainerIsSealedAndOpen() = runBlocking<Unit> {
        val (container, noteId) = containerWithANote()
        scene().use { screen ->
            encrypted(container)
            ask(container, EncryptionAction.Encrypt)
            app.waitUntil("step 1", WAIT) { screen.shows(getString(Res.string.encrypt_title, "Coffre")) }
            screen.typeInField(1, password)
            screen.typeInField(0, password)
            screen.pressKey(Key.Enter)
            app.waitUntil("step 2", WAIT) { screen.shows(getString(Res.string.recovery_title)) }
            val key = screen.shownKey()

            screen.clickText(getString(Res.string.recovery_copy))
            app.waitUntil("copied", WAIT) { app.clipboard.copied == formatRecoveryKeyLines(key) }
            app.waitUntil("said", WAIT) { snackbars().contains(getString(Res.string.recovery_copied)) }
            screen.clickText(getString(Res.string.recovery_save))
            app.waitUntil("saved", WAIT) { app.fileSaver.files.isNotEmpty() }
            val saved = app.fileSaver.files.single()
            assertEquals("txt", saved.extension)
            assertTrue(saved.baseName.contains("Coffre"), saved.baseName)
            val text = saved.bytes.decodeToString()
            assertTrue(key in text && "Coffre" in text, text)
            assertFalse(password in text, "the password is never written")
            screen.clickText(getString(Res.string.recovery_print))
            app.waitUntil("printed", WAIT) { app.printer.pages.isNotEmpty() }
            assertEquals(key, app.printer.pages.single().last())

            screen.clickText(getString(Res.string.recovery_kept))
            val continuer = getString(Res.string.encrypt_continue)
            app.waitUntil("ticked", WAIT) { screen.isEnabled(continuer) }
            screen.clickText(continuer)
            app.waitUntil("encrypted", WAIT) { snackbars().contains(getString(Res.string.encrypt_done, "Coffre")) }
            val now = current(container)
            assertTrue(now.isEncrypted)
            assertTrue(vault.isOpen(now.uuid), "the container stays open")
            assertEquals("", app.noteDao.getNoteById(noteId).first()?.title, "the title is sealed")
            assertEquals(noteTitle, app.noteRepository.getNoteById(noteId).first()?.title, "and shows opened")
        }
    }

    // Locked, nothing of it is anywhere: the editor, the tabs, the explorer, its search, the link
    // picker. Its row asks for the password; three wrong ones wait 1, 2 then 4 s; the right one
    // opens it, and the text is there
    @Test
    fun lockedNothingOfItShowsAndTheUnlockWaitsAfterWrongPasswords() = runBlocking<Unit> {
        val (container, noteId) = containerWithANote()
        scene().use { screen ->
            val plain = encrypted(container)
            screen.encryptThroughTheDialog(plain)
            app.noteRepository.noteEditorSession.openNote(noteId)
            app.waitUntil("the note is on the screen", WAIT) { screen.nodesHolding(marker) > 0 }

            val sealed = current(container)
            ask(sealed, EncryptionAction.Lock)
            app.waitUntil("locked", WAIT) { !vault.isOpen(sealed.uuid) }
            app.settle()
            assertNull(app.openNoteId)
            app.waitUntil("no tab is left", WAIT) { app.tabs.tabListStateFlow.value.isEmpty() }
            for (secret in listOf(marker, noteTitle, folderName)) assertEquals(0, screen.nodesHolding(secret), "« $secret » is on the screen")
            val tree = app.noteRepository.getNotesTreeFlow().first()
            assertTrue(tree.containers.single().isLocked)
            assertTrue(explorerElementsOf(tree.matching(noteTitle, ::matchesExplorerQuery)).isEmpty(), "the search finds it")
            assertEquals("Coffre", explorerElementsOf(tree.matching("Coffre", ::matchesExplorerQuery)).single().name)
            assertTrue(noteLinkChoicesOf(tree, null).none { it.noteId == noteId }, "Lier une note offers it")

            // Its row, clicked: the password, never the container as the open place
            val row = explorerElementsOf(tree).single() as ContainerElement
            assertTrue(row.isLocked && row.children.isEmpty())
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.SelectExplorerItem(row)) }
            app.waitUntil("Déverrouiller", WAIT) { screen.shows(getString(Res.string.unlock_title, "Coffre")) }
            assertNull(app.selectedFolderId)
            val unlock = getString(Res.string.unlock_button)
            for (seconds in listOf(1, 2, 4)) {
                screen.typeInField(0, "mauvais-mot")
                app.waitUntil("Déverrouiller can be clicked", WAIT) { screen.isEnabled(unlock) }
                screen.pressKey(Key.Enter)
                val wait = getString(Res.string.lock_wait, seconds.toString())
                app.waitUntil("the wait of $seconds s", WAIT) { screen.shows(wait) }
                assertFalse(screen.isEnabled(unlock), "Déverrouiller waits")
                assertEquals("", screen.textFields.last().first, "the wrong password is not kept")
            }
            app.waitUntil("the wait is over", WAIT) { screen.shows(getString(Res.string.lock_wrong_password)) }
            assertFalse(vault.isOpen(sealed.uuid))

            screen.typeInField(0, password)
            screen.pressKey(Key.Enter)
            app.waitUntil("open", WAIT) { vault.isOpen(sealed.uuid) }
            app.waitUntil("the dialog is gone", WAIT) { !screen.shows(getString(Res.string.unlock_title, "Coffre")) }
            app.noteRepository.noteEditorSession.openNote(noteId)
            app.waitForEditorText("le texte $marker")
        }
    }

    // A question that names one of its notes and is up when the lock comes (« Supprimer cette
    // note ? » says the note's title) leaves the screen with the key
    @Test
    fun aQuestionThatNamesOneOfItsNotesLeavesTheScreenAtTheLock() = runBlocking<Unit> {
        val (container, _) = containerWithANote()
        scene().use { screen ->
            screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)
            app.ui {
                app.noteeManager.triggerNoteeDialogBox(
                    NoteeDialogBoxStateItem(
                        topCenterImageVector = ActionbarIconPack.Trash,
                        dialogTitleResourceId = Res.string.dialog_box_title_delete_note,
                        dialogTextResourceId = Res.string.dialog_box_text_delete_note,
                        dialogTextArgument = noteTitle,
                        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                        confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                    )
                )
            }
            val question = getString(Res.string.dialog_box_title_delete_note)
            app.waitUntil("the question", WAIT) { screen.shows(question) }
            assertTrue(screen.nodesHolding(noteTitle) > 0, "the question does not name the note")
            ask(sealed, EncryptionAction.Lock)
            app.waitUntil("locked", WAIT) { !vault.isOpen(sealed.uuid) }
            app.waitUntil("the question is gone", WAIT) { !screen.shows(question) }
            app.settle()
            assertEquals(0, screen.nodesHolding(noteTitle), "the note's title stayed on the screen")
        }
    }

    // A dialog opened while wrong passwords typed in an earlier one still make the container wait
    // says the wait at once, and Déverrouiller waits with it: closing the dialog and opening it
    // again tries no faster
    @Test
    fun aDialogOpenedDuringAWaitSaysItAndWaitsToo() = runBlocking<Unit> {
        val (container, _) = containerWithANote()
        scene().use { screen ->
            screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)
            ask(sealed, EncryptionAction.Lock)
            app.waitUntil("locked", WAIT) { !vault.isOpen(sealed.uuid) }
            // Three wrong passwords: 1, 2 then 4 s
            var answer: VaultAnswer = VaultAnswer.Done
            repeat(3) {
                app.waitUntil("the wait before is over", WAIT) { vault.waitsUntil(sealed.uuid) == null }
                answer = vault.unlock(sealed.id, "mauvais-mot".toCharArray())
            }
            assertIs<VaultAnswer.Wrong>(answer)

            ask(sealed, EncryptionAction.Unlock)
            app.waitUntil("Déverrouiller", WAIT) { screen.shows(getString(Res.string.unlock_title, "Coffre")) }
            val said = listOf("4", "3").map { getString(Res.string.container_try_again_in, it) }
            assertTrue(said.any { screen.shows(it) }, "the wait is not said: ${screen.texts.map { it.first }}")
            val unlock = getString(Res.string.unlock_button)
            screen.typeInField(0, password)
            app.settle()
            assertFalse(screen.isEnabled(unlock), "Déverrouiller does not wait")
            screen.pressKey(Key.Enter)
            app.settle()
            assertFalse(vault.isOpen(sealed.uuid), "Enter opened it during the wait")
            app.waitUntil("the wait is over", WAIT) { screen.isEnabled(unlock) }
            screen.pressKey(Key.Enter)
            app.waitUntil("open", WAIT) { vault.isOpen(sealed.uuid) }
        }
    }

    // Changer le mot de passe: the new one opens it, the old one no longer does; then « Mot de passe
    // oublié ? » and the recovery key, typed with a group wrong and too short first, set another
    @Test
    fun theePasswordChangesAndTheRecoveryKeySetsANewOne() = runBlocking<Unit> {
        val (container, _) = containerWithANote()
        scene().use { screen ->
            val key = screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)

            ask(sealed, EncryptionAction.ChangePassword)
            val change = getString(Res.string.lock_change_button)
            app.waitUntil("the dialog", WAIT) { screen.button(change) != null }
            screen.typeInField(2, password)
            screen.typeInField(1, "nouveau-mot-1")
            screen.typeInField(0, "nouveau-mot-1")
            app.waitUntil("can change", WAIT) { screen.isEnabled(change) }
            screen.clickText(change)
            app.waitUntil("changed", WAIT) { snackbars().contains(getString(Res.string.change_password_done)) }

            assertTrue(vault.lock(sealed.id))
            ask(sealed, EncryptionAction.Unlock)
            screen.unlockThroughTheDialog(sealed, password)
            app.waitUntil("the old one is wrong", WAIT) { screen.showsStartingWith(getString(Res.string.lock_wrong_password).removeSuffix(".")) }
            assertFalse(vault.isOpen(sealed.uuid))

            // The recovery key, from Déverrouiller
            delay(1_200)
            screen.clickText(getString(Res.string.unlock_use_recovery))
            val continuer = getString(Res.string.encrypt_continue)
            app.waitUntil("the key's field", WAIT) { screen.button(continuer) != null && screen.textFields.size >= 1 }
            // Group 3 with one character changed
            val groups = key.split('-').toMutableList()
            val third = groups[2]
            groups[2] = (if (third[0] == 'A') 'B' else 'A') + third.drop(1)
            screen.typeInField(0, groups.joinToString("").lowercase())
            assertEquals(groups.joinToString("-"), screen.textFields.last().first, "the key is put in groups as it is typed")
            screen.pressKey(Key.Enter)
            app.waitUntil("group 3 named", WAIT) { screen.shows(getString(Res.string.recovery_group_wrong, 3)) }
            screen.clearField(0)
            // Too short to be put in 8 groups: only its length can be said
            screen.typeInField(0, key.replace("-", "").drop(10))
            screen.pressKey(Key.Enter)
            app.waitUntil("the length said", WAIT) { screen.shows(getString(Res.string.recovery_wrong_length, 30)) }
            screen.clearField(0)
            screen.typeInField(0, key)
            screen.pressKey(Key.Enter)
            val unlock = getString(Res.string.unlock_button)
            app.waitUntil("the new password's step", WAIT) { screen.button(unlock) != null && screen.textFields.size >= 2 }
            screen.typeInField(1, "encore-un-autre")
            screen.typeInField(0, "encore-un-autre")
            screen.pressKey(Key.Enter)
            app.waitUntil("open with the key", WAIT) { vault.isOpen(sealed.uuid) }

            assertTrue(vault.lock(sealed.id))
            assertEquals(com.melanoxy.noteelus.data.vault.VaultAnswer.Done, vault.unlock(sealed.id, "encore-un-autre".toCharArray()))
        }
    }

    // A key that passes its checks and does not open (two whole groups swapped): « Cette clé n'ouvre pas »
    @Test
    fun aKeyThatPassesItsChecksAndDoesNotOpenSaysSo() = runBlocking<Unit> {
        val (container, _) = containerWithANote()
        scene().use { screen ->
            val key = screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)
            assertTrue(vault.lock(sealed.id))
            ask(sealed, EncryptionAction.Unlock)
            app.waitUntil("Déverrouiller", WAIT) { screen.shows(getString(Res.string.unlock_title, "Coffre")) }
            screen.clickText(getString(Res.string.unlock_use_recovery))
            app.waitUntil("the key's field", WAIT) { screen.button(getString(Res.string.encrypt_continue)) != null }
            val groups = key.split('-').toMutableList()
            groups[0] = groups[1].also { groups[1] = groups[0] }
            screen.typeInField(0, groups.joinToString("-"))
            screen.pressKey(Key.Enter)
            val unlock = getString(Res.string.unlock_button)
            app.waitUntil("the new password's step", WAIT) { screen.button(unlock) != null }
            screen.typeInField(1, "encore-un-autre")
            screen.typeInField(0, "encore-un-autre")
            screen.pressKey(Key.Enter)
            app.waitUntil("the key does not open", WAIT) { screen.texts.any { it.first.startsWith(getString(Res.string.recovery_wrong, "Coffre")) } }
            assertFalse(vault.isOpen(sealed.uuid))
        }
    }

    // Retirer le chiffrement: its password, the red button, and the notes are in clear again
    @Test
    fun retirerLeChiffrementPutsTheNotesBackInClear() = runBlocking<Unit> {
        val (container, noteId) = containerWithANote()
        scene().use { screen ->
            screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)
            ask(sealed, EncryptionAction.RemoveEncryption)
            val remove = getString(Res.string.remove_encryption_button)
            app.waitUntil("the question", WAIT) { screen.button(remove) != null }
            screen.typeInField(0, "mauvais-mot")
            screen.clickText(remove)
            app.waitUntil("wrong", WAIT) { screen.showsStartingWith(getString(Res.string.lock_wrong_password).removeSuffix(".")) }
            assertTrue(current(container).isEncrypted)
            delay(1_200)
            screen.typeInField(0, password)
            screen.clickText(remove)
            app.waitUntil("removed", WAIT) { snackbars().contains(getString(Res.string.decrypt_done, "Coffre")) }
            assertFalse(current(container).isEncrypted)
            assertEquals(noteTitle, app.noteDao.getNoteById(noteId).first()?.title)
            assertEquals("le texte $marker", app.noteDao.getNoteById(noteId).first()?.content)
        }
    }

    @Test
    fun retirerLeChiffrementOnLockedContainerWithRecoveryKey() = runBlocking<Unit> {
        val (container, noteId) = containerWithANote()
        scene().use { screen ->
            val key = screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)
            assertTrue(vault.lock(sealed.id))
            app.waitUntil("locked", WAIT) { !vault.isOpen(sealed.uuid) }

            ask(sealed, EncryptionAction.RemoveEncryption)
            val remove = getString(Res.string.remove_encryption_button)
            val useRecovery = getString(Res.string.unlock_use_recovery)
            app.waitUntil("the question", WAIT) { screen.button(remove) != null && screen.shows(useRecovery) }
            screen.clickText(useRecovery)
            app.waitUntil("recovery key field", WAIT) { screen.shows(getString(Res.string.recovery_enter_label)) }
            screen.typeInField(0, key)
            app.waitUntil("remove button enabled", WAIT) { screen.isEnabled(remove) }
            screen.clickText(remove)
            app.waitUntil("removed", WAIT) { snackbars().contains(getString(Res.string.decrypt_done, "Coffre")) }
            assertFalse(current(container).isEncrypted)
            assertEquals(noteTitle, app.noteDao.getNoteById(noteId).first()?.title)
            assertEquals("le texte $marker", app.noteDao.getNoteById(noteId).first()?.content)
        }
    }

    // A lock whose save fails (a full disk) leaves the container open, and says so
    @Test
    fun aLockThatCannotSaveItsNoteSaysSo() = runBlocking<Unit> {
        val (container, noteId) = containerWithANote()
        scene().use { screen ->
            screen.encryptThroughTheDialog(encrypted(container))
            val sealed = current(container)
            val session = app.noteRepository.noteEditorSession
            session.openNote(noteId)
            app.waitForEditorText("le texte $marker")
            session.edit(session.editorStateFlow.value.bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " tapé") }
            app.database.useWriterConnection { connection ->
                connection.usePrepared("CREATE TRIGGER fullDisk BEFORE UPDATE ON note WHEN NEW.id = $noteId BEGIN SELECT RAISE(ABORT, 'disk full'); END") { it.step() }
            }
            ask(sealed, EncryptionAction.Lock)
            app.waitUntil("said", WAIT) { snackbars().contains(getString(Res.string.container_lock_refused, "Coffre")) }
            assertTrue(vault.isOpen(sealed.uuid))
            assertEquals("le texte $marker tapé", app.editorText)
            app.database.useWriterConnection { connection -> connection.usePrepared("DROP TRIGGER fullDisk") { it.step() } }
        }
    }

    // What the key's field does with what is typed: capitals, a dash after each five, the cursor
    // after the same character
    @Test
    fun theKeysFieldGroupsWhatIsTyped() {
        assertEquals(TextFieldValue("7KQ2M-9X", TextRange(8)), groupedKey(TextFieldValue("7kq2m9x", TextRange(7))))
        assertEquals(TextFieldValue("7KQ2M", TextRange(5)), groupedKey(TextFieldValue("7kq2m", TextRange(5))))
        assertEquals(TextFieldValue("7KQ2M-9XD4R", TextRange(2)), groupedKey(TextFieldValue("7k q2m-9xd4r", TextRange(2))))
        assertEquals(TextFieldValue("7KQ2M-9", TextRange(7)), groupedKey(TextFieldValue("7KQ2M--9", TextRange(8))))
        val twoLinePaste = "7KQ2M-9XD4R-AAAAA-BBBBB\nCCCCC-DDDDD-EEEEE-FFFFF"
        assertEquals(
            TextFieldValue("7KQ2M-9XD4R-AAAAA-BBBBB-CCCCC-DDDDD-EEEEE-FFFFF", TextRange(47)),
            groupedKey(TextFieldValue(twoLinePaste, TextRange(twoLinePaste.length))),
        )
        val suite = checkNotNull(com.melanoxy.noteelus.data.cipher.platformCipherSuite())
        val generated = RecoveryKey.random(suite.random)
        try {
            val formatted = generated.formatted().concatToString()
            val reading = RecoveryKey.read(formatRecoveryKeyLines(formatted).toCharArray())
            assertIs<RecoveryKeyReading.Read>(reading)
            reading.key.wipe()
        } finally {
            generated.wipe()
        }
    }
}
