package com.melanoxy.noteelus.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.lock.FakeSystemUnlock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.EncryptionAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_system_other_devices_note
import noteelus.composeapp.generated.resources.container_system_other_method
import noteelus.composeapp.generated.resources.container_system_remember
import noteelus.composeapp.generated.resources.decrypt_done
import noteelus.composeapp.generated.resources.encrypt_continue
import noteelus.composeapp.generated.resources.encrypt_done
import noteelus.composeapp.generated.resources.encrypt_title
import noteelus.composeapp.generated.resources.lock_password
import noteelus.composeapp.generated.resources.lock_system_name_touch_id
import noteelus.composeapp.generated.resources.lock_system_use_touch_id
import noteelus.composeapp.generated.resources.recovery_title
import noteelus.composeapp.generated.resources.remove_encryption_button
import noteelus.composeapp.generated.resources.unlock_title
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

private const val WAIT = 10_000L

class EncryptedContainerBiometricDialogsTest {

    private val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
    private val biometricStore = InMemoryLockStore()
    private val app = EditorTestApp(
        withVault = true,
        autosaveDebounceMillis = 60_000,
        systemUnlock = system,
        biometricStore = biometricStore,
    )
    private val vault = checkNotNull(app.vault)
    private val marker = "bio-court-9911"
    private val noteTitle = "Secret-Bio"

    @AfterTest
    fun close() = app.close()

    private fun scene() = TestScene { App(AppConfiguration(800.dp, 600.dp)) }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun TestScene.shows(text: String) = texts.any { it.first == text }

    private fun TestScene.clickText(text: String) {
        val bounds = allBoundsOf(hasText(text))
        check(bounds.isNotEmpty()) { "No « $text » on the screen" }
        clickAt(bounds.last().center.x, bounds.last().center.y)
    }

    private fun TestScene.isEnabled(label: String): Boolean = allBoundsOf { node ->
        node.config.contains(SemanticsActions.OnClick) && !node.config.contains(SemanticsProperties.Disabled) && node.children.any(hasText(label))
    }.isNotEmpty()

    private suspend fun TestScene.typeInField(fromTheEnd: Int, text: String) {
        val center = textFields.reversed()[fromTheEnd].second
        clickAt(center.x, center.y)
        typeText(text)
        app.waitUntil("the field shows what was typed", WAIT) { textFields.reversed()[fromTheEnd].first.length >= text.length }
    }

    private suspend fun current(container: ContainerEntity) = checkNotNull(app.noteRepository.getContainerById(container.id).first())

    private fun ask(container: ContainerEntity, action: EncryptionAction) =
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ContainerEncryption(container, action)) }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    @Test
    fun encryptWithBiometricsAndShortPasswordThenDecryptViaOtherMethod() = runBlocking<Unit> {
        val containerId = app.noteRepository.createContainer("Coffre")
        val folderId = app.noteRepository.createFolder(FolderEntity(name = "Dossier", containerId = containerId))
        val noteId = app.noteRepository.createNote(NotePlace.Folder(folderId), noteTitle, "texte $marker", Uuid.random().toString())
        val container = checkNotNull(app.noteRepository.getContainerById(containerId).first())

        scene().use { screen ->
            app.waitUntil("App listens to the events", WAIT) { app.noteeManager.isListenedTo }
            ask(container, EncryptionAction.Encrypt)
            app.waitUntil("step 1", WAIT) { screen.shows(getString(Res.string.encrypt_title, "Coffre")) }

            val touchIdName = getString(Res.string.lock_system_name_touch_id)
            val rememberBio = getString(Res.string.container_system_remember, touchIdName)
            val otherDevicesNote = getString(Res.string.container_system_other_devices_note)
            val continuer = getString(Res.string.encrypt_continue)
            assertTrue(screen.shows(rememberBio))
            assertTrue(screen.shows(otherDevicesNote))
            assertFalse(screen.isEnabled(continuer), "Continuer stays disabled without a password even when biometrics are checked")

            // Enter short password "12" while keeping biometrics checked
            screen.typeInField(1, "12")
            screen.typeInField(0, "12")
            app.waitUntil("Continuer enabled", WAIT) { screen.isEnabled(continuer) }
            screen.clickText(continuer)

            app.waitUntil("step 2", WAIT) { screen.shows(getString(Res.string.recovery_title)) }
            screen.toggles.first { it.first == ToggleableState.Off }.second.let { screen.clickAt(it.x, it.y) }
            app.waitUntil("Continuer enabled on step 2", WAIT) { screen.isEnabled(continuer) }
            screen.clickText(continuer)
            app.waitUntil("encrypted", WAIT) { snackbars().contains(getString(Res.string.encrypt_done, "Coffre")) }

            val sealed = current(container)
            assertTrue(vault.hasSystemUnlock(sealed.uuid))
            assertFalse(vault.isSystemOnly(sealed.uuid))

            // Lock container, then unlock via "Autre méthode" + short password "12"
            assertTrue(vault.lock(sealed.id))
            app.waitUntil("locked", WAIT) { !vault.isOpen(sealed.uuid) }
            system.answer = SystemAnswer.Cancelled

            ask(sealed, EncryptionAction.Unlock)
            val useTouchId = getString(Res.string.lock_system_use_touch_id)
            val otherMethod = getString(Res.string.container_system_other_method)
            val pwLabel = getString(Res.string.lock_password)
            app.waitUntil("unlock dialog shows biometrics first and other method", WAIT) {
                screen.shows(getString(Res.string.unlock_title, "Coffre")) && screen.shows(useTouchId) && screen.shows(otherMethod)
            }
            assertFalse(screen.shows(pwLabel), "password field hidden until Other method is chosen")

            screen.clickText(otherMethod)
            app.waitUntil("password field appears", WAIT) { screen.shows(pwLabel) }
            screen.typeInField(0, "12")
            screen.pressKey(Key.Enter)
            app.waitUntil("unlocked with short password", WAIT) { vault.isOpen(sealed.uuid) }

            // Lock again, then remove encryption via "Autre méthode" + short password "12"
            assertTrue(vault.lock(sealed.id))
            app.waitUntil("locked again", WAIT) { !vault.isOpen(sealed.uuid) }

            ask(sealed, EncryptionAction.RemoveEncryption)
            val remove = getString(Res.string.remove_encryption_button)
            app.waitUntil("remove dialog shows biometrics first and other method", WAIT) {
                screen.shows(useTouchId) && screen.shows(otherMethod)
            }
            assertFalse(screen.shows(pwLabel), "password field hidden until Other method is chosen")

            screen.clickText(otherMethod)
            app.waitUntil("password field appears for removal", WAIT) { screen.shows(pwLabel) && screen.shows(remove) }
            screen.typeInField(0, "12")
            app.waitUntil("remove enabled", WAIT) { screen.isEnabled(remove) }
            screen.clickText(remove)
            app.waitUntil("removed", WAIT) { snackbars().contains(getString(Res.string.decrypt_done, "Coffre")) }

            assertFalse(current(container).isEncrypted)
            assertEquals(noteTitle, app.noteDao.getNoteById(noteId).first()?.title)
            assertEquals("texte $marker", app.noteDao.getNoteById(noteId).first()?.content)
        }
    }

    @Test
    fun createKeychainRequiresPasswordEvenWhenBiometricsChecked() = runBlocking<Unit> {
        val dialogs = checkNotNull(app.containerDialogs)
        scene().use { screen ->
            app.waitUntil("App listens to the events", WAIT) { app.noteeManager.isListenedTo }
            app.ui { dialogs.startCreateKeychain("Trousseau", ContainerColor.Blue, spaceId = null) }
            app.waitUntil("keychain dialog step 1", WAIT) { screen.shows(getString(Res.string.encrypt_title, "Trousseau")) }

            val touchIdName = getString(Res.string.lock_system_name_touch_id)
            val rememberBio = getString(Res.string.container_system_remember, touchIdName)
            val otherDevicesNote = getString(Res.string.container_system_other_devices_note)
            val continuer = getString(Res.string.encrypt_continue)
            assertTrue(screen.shows(rememberBio))
            assertTrue(screen.shows(otherDevicesNote))
            assertFalse(screen.isEnabled(continuer), "Continuer stays disabled without a password on Keychain creation")

            screen.typeInField(1, "mot-de-passe")
            screen.typeInField(0, "mot-de-passe")
            app.waitUntil("Continuer enabled once matching passwords are typed", WAIT) { screen.isEnabled(continuer) }
            screen.clickText(continuer)

            app.waitUntil("step 2 recovery key", WAIT) { screen.shows(getString(Res.string.recovery_title)) }
            screen.toggles.first { it.first == ToggleableState.Off }.second.let { screen.clickAt(it.x, it.y) }
            app.waitUntil("Continuer enabled on step 2", WAIT) { screen.isEnabled(continuer) }
            screen.clickText(continuer)
            app.waitUntil("keychain created", WAIT) { snackbars().contains(getString(Res.string.encrypt_done, "Trousseau")) }
        }
    }
}
