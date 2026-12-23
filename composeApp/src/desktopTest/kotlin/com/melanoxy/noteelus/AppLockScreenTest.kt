package com.melanoxy.noteelus

import noteelus.composeapp.generated.resources.settings_section_lock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.lock.PasswordCheck
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.isActive
import org.koin.core.module.dsl.viewModel
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_account_reset_note
import noteelus.composeapp.generated.resources.lock_change_button
import noteelus.composeapp.generated.resources.lock_settings_change
import noteelus.composeapp.generated.resources.lock_forgot
import noteelus.composeapp.generated.resources.lock_no_account_warning
import noteelus.composeapp.generated.resources.lock_other_account
import noteelus.composeapp.generated.resources.lock_passwords_differ
import noteelus.composeapp.generated.resources.lock_reset_sign_in
import noteelus.composeapp.generated.resources.lock_set_password
import noteelus.composeapp.generated.resources.lock_sign_out
import noteelus.composeapp.generated.resources.lock_title
import noteelus.composeapp.generated.resources.lock_unlock
import noteelus.composeapp.generated.resources.lock_wrong_password
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The lock as App shows it: the whole window is the lock screen and nothing of the notes is in the
// composition, read from the semantics of every layer; the first password's dialog; and the way
// back in when the password is forgotten
// Long enough for a busy machine: each wait ends as soon as what it waits for is there
private const val WAIT = 10_000L

class AppLockScreenTest {

    // Autosave waits long: only the lock's own save can write the note in the time of a test
    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private var noteId = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val secret = "lait-secret-4242"

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
    }

    private suspend fun appWithLock(auth: FakeDriveAuth = FakeDriveAuth()): AppLock {
        val lock = AppLock(InMemoryLockStore(), auth, scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val (_, notes) = app.folder("Projets", "Courses" to "$secret et du pain")
        noteId = notes.single().id
        app.noteRepository.noteEditorSession.openNote(noteId)
        app.settle()
        return lock
    }

    private fun scene() = TestScene { App(AppConfiguration(800.dp, 600.dp)) }

    // Every node of every layer, the popups' too, that holds the text in any of its properties
    private fun TestScene.nodesHolding(text: String): Int =
        allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains(text) } }.size

    // Clicks what holds this text by its click action, whether or not it is in sight: the smallest
    // of the nodes that can be clicked and have the text in them
    private fun TestScene.pressByAction(text: String): Boolean {
        fun holds(node: SemanticsNode): Boolean =
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true || node.children.any(::holds)
        var click: (() -> Boolean)? = null
        var nodes = Int.MAX_VALUE
        fun size(node: SemanticsNode): Int = 1 + node.children.sumOf(::size)
        allBoundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.OnClick)?.action
            if (action != null && holds(node) && size(node) < nodes) {
                click = action
                nodes = size(node)
            }
            false
        }
        val found = click ?: return false
        app.ui { found() }
        return true
    }

    private fun TestScene.shows(text: String) = texts.any { it.first == text }

    private fun TestScene.clickText(text: String) {
        val bounds = allBoundsOf { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
        check(bounds.isNotEmpty()) { "No « $text » on the screen" }
        clickAt(bounds.first().center.x, bounds.first().center.y)
    }

    // Clicks in the field there, then types. Counted from the end: a dialog's fields come after the
    // editor's
    private suspend fun TestScene.typeInField(fromTheEnd: Int, text: String) {
        val center = textFields.reversed()[fromTheEnd].second
        clickAt(center.x, center.y)
        typeText(text)
        // The button reads the field as it was last composed: the click waits for it
        app.waitUntil("the field shows what was typed", WAIT) { textFields.reversed()[fromTheEnd].first.length >= text.length }
    }

    @Test
    fun nothingOfANoteIsInTheCompositionWhileLocked() = runBlocking {
        val lock = appWithLock()
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }

            assertTrue(lock.setPassword("bon", lockNow = true))
            val title = getString(Res.string.lock_title)
            app.waitUntil("the lock screen", WAIT) { screen.shows(title) }
            app.settle()
            assertEquals(0, screen.nodesHolding(secret), "a note is still composed under the lock")
            assertEquals(0, screen.nodesHolding("Courses"), "the explorer is still composed under the lock")
            assertEquals(1, screen.textFields.size, "only the password field")

            // A wrong password says so, and the field is emptied
            screen.typeInField(0, "mauvais")
            screen.clickText(getString(Res.string.lock_unlock))
            val wrongSaid = getString(Res.string.lock_wrong_password).removeSuffix(".")
            app.waitUntil("the wrong password is said", WAIT) { screen.texts.any { it.first.startsWith(wrongSaid) } }
            assertEquals("", screen.textFields.single().first)
            assertTrue(lock.state.value.isLocked)
            assertEquals(0, screen.nodesHolding(secret))

            // After the wait, the right one opens the app on the note again
            delay(lock.millisUntilRetry() + 100)
            screen.typeInField(0, "bon")
            screen.pressKey(Key.Enter)
            app.waitUntil("unlocked", WAIT) { !lock.state.value.isLocked }
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
        }
    }

    @Test
    fun theFirstPasswordWaitsUntilBothMatchAndSaysWhy() = runBlocking {
        val lock = appWithLock()
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            lock.onPadlock()
            val setPassword = getString(Res.string.lock_set_password)
            app.waitUntil("the dialog", WAIT) { screen.shows(setPassword) }
            assertTrue(screen.shows(getString(Res.string.lock_account_reset_note, "owner@example.com")))

            screen.typeInField(1, "abc")
            screen.typeInField(0, "abd")
            val differ = getString(Res.string.lock_passwords_differ)
            app.waitUntil("why it waits", WAIT) { screen.shows(differ) }
            screen.clickText(setPassword)
            app.settle()
            assertFalse(lock.state.value.hasPassword, "the button waits until both match")

            screen.pressKey(Key.Backspace)
            screen.typeText("c")
            app.waitUntil("they match", WAIT) { !screen.shows(differ) && screen.textFields.last().first.length == 3 }
            screen.clickText(setPassword)
            app.waitUntil("set, and locked at once", WAIT) { lock.state.value.isLocked }
            assertTrue(lock.state.value.hasPassword)
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            assertEquals(0, screen.nodesHolding(secret))
        }
    }

    @Test
    fun withoutAnAccountTheFirstPasswordsDialogSaysAForgottenOneCannotBeReset() = runBlocking {
        val auth = FakeDriveAuth().apply { accountState.value = DriveAccount.SignedOut }
        val lock = appWithLock(auth)
        scene().use { screen ->
            lock.onPadlock()
            val warning = getString(Res.string.lock_no_account_warning)
            app.waitUntil("the warning", WAIT) { screen.shows(warning) }
        }
    }

    @Test
    fun aForgottenPasswordComesBackOnlyWithTheSameAccount() = runBlocking {
        val auth = FakeDriveAuth()
        val lock = appWithLock(auth)
        lock.setPassword("oublié", lockNow = true)
        scene().use { screen ->
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            screen.clickText(getString(Res.string.lock_forgot))
            val signOut = getString(Res.string.lock_sign_out)
            app.waitUntil("the dialog", WAIT) { screen.shows(signOut) }
            screen.clickText(signOut)
            app.waitUntil("signed out", WAIT) { auth.account.value == DriveAccount.SignedOut }

            val signIn = getString(Res.string.lock_reset_sign_in)
            app.waitUntil("the way back in", WAIT) { screen.shows(signIn) }
            auth.signInEmail = "intruder@example.com"
            screen.clickText(signIn)
            val other = getString(Res.string.lock_other_account, "intruder@example.com")
            app.waitUntil("another account is refused", WAIT) { screen.shows(other) }
            assertEquals(DriveAccount.SignedOut, auth.account.value)
            assertTrue(lock.state.value.isLocked)
            assertEquals(0, screen.nodesHolding(secret))

            auth.signInEmail = "owner@example.com"
            screen.clickText(signIn)
            app.waitUntil("unlocked", WAIT) { !lock.state.value.isLocked }
            assertFalse(lock.state.value.hasPassword)
            app.waitUntil("a new password is asked for", WAIT) { screen.shows(getString(Res.string.lock_set_password)) }
        }
    }

    @Test
    fun reglagesChangeThePasswordOnlyWithTheCurrentOne() = runBlocking {
        val lock = appWithLock()
        lock.setPassword("ancien", lockNow = false)
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            app.noteeManager.requestSettings()
            val change = getString(Res.string.lock_settings_change)
            // Réglages' sections are folded: Verrouillage opens by its heading, wherever it is
            // in the list, and then shows its row
            val heading = getString(Res.string.settings_section_lock)
            app.waitUntil("Réglages show", WAIT) { screen.pressByAction(heading) }
            app.waitUntil("Verrouillage", WAIT) { screen.shows(change) }
            assertTrue(screen.pressByAction(change))
            val button = getString(Res.string.lock_change_button)
            app.waitUntil("the dialog", WAIT) { screen.shows(button) }

            screen.typeInField(2, "faux")
            screen.typeInField(1, "neuf")
            screen.typeInField(0, "neuf")
            screen.clickText(button)
            app.waitUntil("the wrong one is said", WAIT) { screen.texts.any { it.first.startsWith(getString(Res.string.lock_wrong_password).removeSuffix(".")) } }
            assertTrue(screen.shows(button), "the dialog stays")

            delay(lock.millisUntilRetry() + 100)
            screen.typeInField(2, "ancien")
            screen.typeInField(1, "neuf")
            screen.typeInField(0, "neuf")
            screen.pressKey(Key.Enter)
            app.waitUntil("the dialog closes", WAIT) { !screen.shows(button) }
            lock.lock()
            assertEquals(com.melanoxy.noteelus.data.lock.PasswordCheck.Right, lock.unlock("neuf"))
        }
    }

    @Test
    fun theScreensKeepTheirViewModelsAcrossALock() = runBlocking {
        // The app's own way: a new ViewModel for each screen that asks, not the test app's single one
        val made = java.util.concurrent.CopyOnWriteArrayList<CompositionViewModel>()
        loadKoinModules(module { viewModel { CompositionViewModel().also { made += it } } })
        val lock = appWithLock()
        lock.setPassword("bon", lockNow = false)
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            repeat(2) {
                lock.lock()
                app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
                assertEquals(PasswordCheck.Right, lock.unlock("bon"))
                app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
            }
            // Made again under the lock, the old one would never be cleared and would keep working
            assertEquals(1, made.size, "the pane's ViewModel was made again")
            assertTrue(made.single().viewModelScope.isActive)
        }
    }

    @Test
    fun whatWasTypedIsSavedAsTheLockComesOn() = runBlocking {
        val lock = appWithLock()
        lock.setPassword("bon", lockNow = false)
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            val typed = "$secret et du pain, du lait"
            app.type(typed)
            app.waitForEditorText(typed)
            lock.lock()
            app.waitForDatabaseText(noteId, typed)
        }
    }
}
